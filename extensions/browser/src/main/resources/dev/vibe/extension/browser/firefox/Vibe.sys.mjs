/* The Firefox side of Vibe's browser. It runs without a window, sends pictures to the game and takes its input. */
import { setTimeout, setInterval } from "resource://gre/modules/Timer.sys.mjs";

const UBLOCK = "uBlock0@raymondhill.net";
const JSON_MESSAGE = 1, FRAME = 2;
const log = text => dump("Vibe browser: " + text + "\n");

export function start() {
  ChromeUtils.registerWindowActor("VibeMedia", {
    parent: { esModuleURI: "resource://vibe/VibeMediaParent.sys.mjs" },
    child: { esModuleURI: "resource://vibe/VibeMediaChild.sys.mjs" },
    allFrames: true,
    messageManagerGroups: ["browsers"],
  });
  let host = null;
  Services.obs.addObserver(win => {
    try {
      if (!host) host = new Host(win);
      else host.adopt(win);
    } catch (error) {
      log(error + "\n" + error.stack);
    }
  }, "browser-delayed-startup-finished");
}

class Host {
  constructor(win) {
    this.win = win;
    this.gBrowser = win.gBrowser;
    this.capture = { on: false };
    this.video = null;
    this.last = null;
    this.menu = null;
    this.menuAt = { x: 0, y: 0 };
    this.clipboard = "";
    this.sending = false;
    this.connect();
    this.input = { window: win, parent: win, _EU_Ci: Ci, _EU_Cc: Cc };
    Services.scriptloader.loadSubScript("chrome://remote/content/external/EventUtils.js", this.input);
    const changed = () => this.changed();
    for (const type of ["TabOpen", "TabClose", "TabSelect", "TabAttrModified", "TabMove"])
      this.gBrowser.tabContainer.addEventListener(type, changed);
    this.progress = { onLocationChange: changed, onStateChange: changed };
    this.gBrowser.addTabsProgressListener(this.progress);
    win.addEventListener("popupshowing", event => this.popup(event), true);
    win.addEventListener("popuphidden", event => {
      if (event.target.parentNode?.id === "ContentSelectDropdown") this.showMenu(null);
    }, true);
    for (const type of ["MozDOMFullscreen:Entered", "MozDOMFullscreen:Exited"]) win.addEventListener(type, changed);
    this.downloads();
    setInterval(() => {
      this.resize();
      this.findVideo();
    }, 300);
    this.loop();
    this.begin();
  }

  connect() {
    const port = Number(Services.env.get("VIBE_BROWSER_PORT"));
    const socket = Cc["@mozilla.org/network/socket-transport-service;1"].getService(Ci.nsISocketTransportService)
      .createTransport([], "127.0.0.1", port, null, null);
    this.output = socket.openOutputStream(0, 1 << 20, 32);
    this.queue = [];
    this.sendText({ type: "hello", token: Services.env.get("VIBE_BROWSER_TOKEN") });
    const pump = Cc["@mozilla.org/network/input-stream-pump;1"].createInstance(Ci.nsIInputStreamPump);
    pump.init(socket.openInputStream(0, 0, 0), 0, 0, true);
    let pending = "";
    const decoder = new TextDecoder();
    pump.asyncRead({
      onStartRequest() {},
      // The game is gone, so there is nobody left to show anything to.
      onStopRequest: () => this.quit(),
      onDataAvailable: (request, stream, offset, count) => {
        const reader = Cc["@mozilla.org/binaryinputstream;1"].createInstance(Ci.nsIBinaryInputStream);
        reader.setInputStream(stream);
        pending += decoder.decode(new Uint8Array(reader.readByteArray(count)), { stream: true });
        const lines = pending.split("\n");
        pending = lines.pop();
        for (const line of lines) {
          try {
            this.receive(JSON.parse(line));
          } catch (error) {
            log(error + "\n" + error.stack);
          }
        }
      },
    });
  }

  quit() {
    if (this.quitting) return;
    this.quitting = true;
    Services.startup.quit(Ci.nsIAppStartup.eForceQuit);
  }

  /** Blocks ads from the first page on, so that page waits for uBlock Origin. */
  async begin() {
    const { AddonManager } = ChromeUtils.importESModule("resource://gre/modules/AddonManager.sys.mjs");
    let addon = null;
    for (let i = 0; i < 80 && !this.quitting; i++) {
      addon = await AddonManager.getAddonByID(UBLOCK);
      if (addon?.isActive || addon?.userDisabled) break;
      await new Promise(done => setTimeout(done, 250));
    }
    this.ublock = addon?.isActive ? addon.version : "";
    this.ready = true;
    this.changed();
    AddonManager.addAddonListener({
      onEnabled: a => this.blocker(a, a.version), onDisabled: a => this.blocker(a, ""),
      onInstalled: a => this.blocker(a, a.version), onUninstalled: a => this.blocker(a, ""),
    });
  }

  blocker(addon, version) {
    if (addon.id !== UBLOCK) return;
    this.ublock = version;
    this.changed();
  }

  /** Another window of Firefox can't be shown. Its pages move over. */
  adopt(win) {
    if (win === this.win) return;
    for (const tab of [...win.gBrowser.tabs]) {
      const url = tab.linkedBrowser.currentURI.spec;
      if (url !== "about:blank") this.open(url, true);
    }
    win.close();
  }

  async downloads() {
    const { Downloads } = ChromeUtils.importESModule("resource://gre/modules/Downloads.sys.mjs");
    const list = await Downloads.getList(Downloads.ALL), known = new Set(await list.getAll()), done = new Set(known);
    const name = download => download.target.path.split(/[\\/]/).pop();
    await list.addView({
      onDownloadAdded: download => {
        if (!known.has(download)) this.sendText({ type: "notice", title: "Downloading", text: name(download) });
      },
      onDownloadChanged: download => {
        if (done.has(download) || !download.succeeded) return;
        done.add(download);
        this.sendText({ type: "notice", title: "Saved to Downloads", text: name(download) });
      },
    });
  }

  // Messages to the game

  sendText(message) {
    this.send(JSON_MESSAGE, new TextEncoder().encode(JSON.stringify(message)));
  }

  send(type, ...parts) {
    const length = parts.reduce((sum, part) => sum + part.byteLength, 0);
    const data = new Uint8Array(5 + length);
    new DataView(data.buffer).setUint8(0, type);
    new DataView(data.buffer).setUint32(1, length);
    let at = 5;
    for (const part of parts) {
      data.set(part, at);
      at += part.byteLength;
    }
    return new Promise(done => {
      this.queue.push({ data, done });
      if (!this.sending) this.drain();
    });
  }

  drain() {
    const next = this.queue.shift();
    this.sending = !!next;
    if (!next || this.quitting) return;
    const source = Cc["@mozilla.org/io/arraybuffer-input-stream;1"].createInstance(Ci.nsIArrayBufferInputStream);
    source.setData(next.data.buffer, 0, next.data.byteLength);
    const copier = Cc["@mozilla.org/network/async-stream-copier;1"].createInstance(Ci.nsIAsyncStreamCopier);
    copier.init(source, this.output, null, true, false, 1 << 20, true, false);
    copier.asyncCopy({
      onStartRequest() {},
      onStopRequest: (request, status) => {
        next.done();
        if (Components.isSuccessCode(status)) this.drain();
        else this.quit();
      },
    }, null);
  }

  changed() {
    if (this.stateTimer) return;
    this.stateTimer = setTimeout(() => {
      this.stateTimer = null;
      const browser = this.gBrowser.selectedBrowser;
      const state = JSON.stringify({
        type: "state", ready: !!this.ready, ublock: this.ublock ?? "",
        selected: this.gBrowser.tabs.indexOf(this.gBrowser.selectedTab),
        back: browser.canGoBack, forward: browser.canGoForward,
        tabs: [...this.gBrowser.tabs].map(tab => ({
          title: tab.label, url: this.address(tab.linkedBrowser), loading: tab.hasAttribute("busy"),
          sound: tab.hasAttribute("soundplaying"), muted: tab.hasAttribute("muted"),
        })),
        video: !!this.video, playing: !!this.video?.playing,
        fullscreen: this.win.document.documentElement.hasAttribute("inDOMFullscreen"),
      });
      if (state === this.state) return;
      this.state = state;
      this.send(JSON_MESSAGE, new TextEncoder().encode(state));
    }, 40);
  }

  address(browser) {
    const url = browser.userTypedValue && browser.webProgress?.isLoadingDocument ? browser.userTypedValue : browser.currentURI?.spec ?? "";
    return /^(about:(blank|newtab|home|privatebrowsing)$|chrome:)/.test(url) ? "" : url.slice(0, 4096);
  }

  // Pictures

  /** Where the page is inside Firefox's own window. */
  page() {
    const rect = this.gBrowser.selectedBrowser.getBoundingClientRect();
    return { x: rect.x, y: rect.y, width: Math.max(1, rect.width), height: Math.max(1, rect.height) };
  }

  async findVideo() {
    if (this.searching || this.quitting) return;
    this.searching = true;
    try {
      const found = [];
      await Promise.all(this.contexts().map(async context => {
        const rect = await this.ask(context, "Vibe:Rect");
        if (rect) found.push(rect);
      }));
      let best = null;
      for (const video of found)
        if (!best || video.area * (video.playing ? 4 : 1) > best.area * (best.playing ? 4 : 1)) best = video;
      const before = this.video;
      this.video = best && { ...best, x: best.x - this.win.mozInnerScreenX, y: best.y - this.win.mozInnerScreenY };
      if (!before !== !this.video || before?.playing !== this.video?.playing) this.changed();
    } finally {
      this.searching = false;
    }
  }

  contexts() {
    return this.gBrowser.selectedBrowser.browsingContext?.getAllBrowsingContextsInSubtree() ?? [];
  }

  async ask(context, message) {
    try {
      return await Promise.race([
        context.currentWindowGlobal.getActor("VibeMedia").sendQuery(message),
        new Promise(done => setTimeout(done, 2000)),
      ]);
    } catch {
      return null; // The frame is gone.
    }
  }

  /** The visible part of the video, or null while most of it is scrolled away. */
  cropped() {
    const page = this.page(), video = this.video;
    if (!video) return null;
    const x = Math.max(page.x, video.x), y = Math.max(page.y, video.y);
    const right = Math.min(page.x + page.width, video.x + video.width), bottom = Math.min(page.y + page.height, video.y + video.height);
    if (right <= x || bottom <= y || (right - x) * (bottom - y) < video.width * video.height * .6) return null;
    return { x, y, width: right - x, height: bottom - y };
  }

  async loop() {
    const { win } = this;
    let canvas = null, context = null;
    while (!this.quitting) {
      const begun = win.performance.now(), capture = this.capture;
      if (capture.on && win.gBrowser) {
        try {
          const crop = capture.video ? this.cropped() : null, rect = crop ?? this.page();
          const scale = Math.min(1, capture.width / rect.width, capture.height / rect.height);
          const width = Math.max(1, Math.floor(rect.width * scale)), height = Math.max(1, Math.floor(rect.height * scale));
          const picture = await win.browsingContext.currentWindowGlobal
            .drawSnapshot(new win.DOMRect(rect.x, rect.y, rect.width, rect.height), scale, "white");
          if (!canvas || canvas.width !== width || canvas.height !== height) {
            canvas = new win.OffscreenCanvas(width, height);
            context = canvas.getContext("2d", { willReadFrequently: true, alpha: false });
            this.last = null;
          }
          context.drawImage(picture, 0, 0);
          picture.close();
          await this.frame(context.getImageData(0, 0, width, height).data, width, height, !!crop);
        } catch (error) {
          if (!this.quitting) log("picture: " + error);
          await new Promise(done => setTimeout(done, 100));
        }
      }
      const wait = capture.on ? 1000 / capture.fps - (win.performance.now() - begun) : 1000;
      await new Promise(done => {
        this.wake = done;
        setTimeout(done, Math.max(1, wait));
      });
    }
  }

  /** Sends only the rows that changed. */
  async frame(data, width, height, video) {
    const pixels = new Uint32Array(data.buffer, data.byteOffset, data.byteLength / 4), last = this.last;
    let from = 0, to = pixels.length;
    if (last && last.length === pixels.length && !this.resend && this.lastVideo === video) {
      while (from < to && pixels[from] === last[from]) from++;
      if (from === to) return;
      while (pixels[to - 1] === last[to - 1]) to--;
    }
    this.resend = false;
    this.last = pixels;
    this.lastVideo = video;
    const top = Math.floor(from / width), bottom = Math.ceil(to / width);
    const head = new DataView(new ArrayBuffer(17));
    [width, height, top, bottom - top].forEach((value, i) => head.setInt32(i * 4, value));
    head.setUint8(16, video ? 1 : 0);
    await this.send(FRAME, new Uint8Array(head.buffer), new Uint8Array(data.buffer, data.byteOffset + top * width * 4, (bottom - top) * width * 4));
  }

  // Input

  receive(message) {
    const { win, gBrowser } = this, browser = gBrowser.selectedBrowser;
    switch (message.type) {
      case "capture": {
        const again = message.on && !this.capture.on;
        this.capture = message;
        if (again) this.resend = true;
        this.wake?.();
        break;
      }
      case "size":
        this.size = message;
        this.resize();
        break;
      case "open": this.open(message.url, message.tab); break;
      case "select": if (gBrowser.tabs[message.index]) gBrowser.selectedTab = gBrowser.tabs[message.index]; break;
      case "close": if (gBrowser.tabs[message.index]) this.close(gBrowser.tabs[message.index]); break;
      case "back": browser.goBack(); break;
      case "forward": browser.goForward(); break;
      case "reload": browser.reload(); break;
      case "stop": browser.stop(); break;
      case "window": win.FullScreen.exitDomFullScreen(); break;
      case "ublock": this.openBlocker(); break;
      case "mute": for (const tab of gBrowser.tabs) if (tab.linkedBrowser.audioMuted !== message.on) tab.toggleMuteAudio(); break;
      case "toggle": this.toggle(); break;
      case "choose": this.choose(message.index); break;
      case "mouse": this.mouse(message); break;
      case "wheel": this.wheel(message); break;
      case "key": this.key(message); break;
      case "text": this.type(message.text); break;
      case "quit": this.quit(); break;
    }
  }

  resize() {
    if (!this.size) return;
    const { win } = this, page = this.page(), { width, height } = this.size;
    if (Math.round(page.width) === width && Math.round(page.height) === height) return;
    win.resizeBy(width - Math.round(page.width), height - Math.round(page.height));
  }

  open(url, tab) {
    const options = { triggeringPrincipal: Services.scriptSecurityManager.getSystemPrincipal() };
    const target = Services.io.newURI(url);
    if (tab) this.gBrowser.selectedTab = this.gBrowser.addTab(target.spec, options);
    else this.gBrowser.selectedBrowser.loadURI(target, options);
  }

  close(tab) {
    if (this.gBrowser.tabs.length === 1) this.gBrowser.selectedTab = this.gBrowser.addTrustedTab("about:blank");
    this.gBrowser.removeTab(tab);
  }

  /** uBlock Origin's own panel for the current page. Firefox would show it in a popup, here it is a tab. */
  openBlocker() {
    const policy = WebExtensionPolicy.getByID(UBLOCK);
    if (!policy) {
      this.gBrowser.selectedTab = this.gBrowser.addTrustedTab("about:addons");
      return;
    }
    const tracker = ChromeUtils.importESModule("resource://gre/modules/ExtensionParent.sys.mjs").ExtensionParent.apiManager.global.tabTracker;
    const url = policy.getURL("popup-fenix.html?tabId=" + tracker.getId(this.gBrowser.selectedTab));
    this.gBrowser.selectedTab = this.gBrowser.addTab(url, { triggeringPrincipal: policy.extension.principal, relatedToCurrent: true });
  }

  async toggle() {
    // The biggest player first, then whatever else answers.
    for (const context of this.contexts()) if (await this.ask(context, "Vibe:Toggle")) break;
    this.findVideo();
  }

  modifiers(message) {
    const bits = message.modifiers ?? 0;
    return { shiftKey: !!(bits & 1), ctrlKey: !!(bits & 2), altKey: !!(bits & 4), metaKey: !!(bits & 8) };
  }

  point(message) {
    const page = this.page();
    return [page.x + message.x * page.width, page.y + message.y * page.height];
  }

  mouse(message) {
    const [x, y] = this.point(message);
    this.menuAt = { x: message.x, y: message.y };
    this.input.synthesizeMouseAtPoint(x, y, {
      type: message.action, button: message.button ?? 0, buttons: message.buttons ?? 0, clickCount: message.clicks ?? 1,
      isSynthesized: false, ...this.modifiers(message),
    }, this.win);
    if (message.action === "mouseup" && message.button === 2)
      this.input.synthesizeMouseAtPoint(x, y, { type: "contextmenu", button: 2, isSynthesized: false, ...this.modifiers(message) }, this.win);
    if (message.action === "mouseup") setTimeout(() => this.copied(), 200);
  }

  wheel(message) {
    const [x, y] = this.point(message);
    this.input.synthesizeWheelAtPoint(x, y, {
      deltaX: message.dx ?? 0, deltaY: message.dy ?? 0, deltaMode: this.win.WheelEvent.DOM_DELTA_LINE,
      lineOrPageDeltaX: Math.trunc(message.dx ?? 0), lineOrPageDeltaY: Math.trunc(message.dy ?? 0), ...this.modifiers(message),
    }, this.win);
  }

  key(message) {
    const named = message.key.length > 1, options = { type: message.action, repeat: message.repeat ? 1 : undefined, ...this.modifiers(message) };
    if (message.paste !== undefined) {
      this.clipboard = message.paste;
      Cc["@mozilla.org/widget/clipboardhelper;1"].getService(Ci.nsIClipboardHelper).copyString(message.paste);
    }
    this.input.synthesizeKey(named ? "KEY_" + message.key : message.key, options, this.win);
    if (message.action === "keydown" && message.modifiers) setTimeout(() => this.copied(), 200);
  }

  type(text) {
    for (const letter of text) {
      if (letter.length === 1) this.input.synthesizeKey(letter, {}, this.win);
      else this.input.synthesizeComposition({ type: "compositioncommit", data: letter, key: { key: "KEY_Enter" } }, this.win);
    }
  }

  /** Text that was copied in the page belongs into the clipboard of the computer. */
  copied() {
    try {
      const transfer = Cc["@mozilla.org/widget/transferable;1"].createInstance(Ci.nsITransferable);
      transfer.init(null);
      transfer.addDataFlavor("text/plain");
      Services.clipboard.getData(transfer, Ci.nsIClipboard.kGlobalClipboard);
      const value = {};
      transfer.getTransferData("text/plain", value);
      const text = value.value.QueryInterface(Ci.nsISupportsString).data;
      if (!text || text === this.clipboard || text.length > 1 << 20) return;
      this.clipboard = text;
      this.sendText({ type: "clipboard", text });
    } catch { /* Nothing was copied yet. */ }
  }

  // Menus. Firefox would open windows for them, so the game draws them instead.

  popup(event) {
    const popup = event.target;
    if (popup.parentNode?.id === "ContentSelectDropdown") {
      const items = [...popup.children].filter(item => !item.hidden && item.localName !== "menuseparator");
      const selected = popup.parentNode.selectedItem;
      this.showMenu(items.map(item => ({
        label: item.getAttribute("label") ?? "", enabled: item.localName === "menuitem" && item.getAttribute("disabled") !== "true",
        selected: item === selected, run: () => {
          item.doCommand();
          popup.hidePopup();
        },
      })), () => popup.hidePopup());
      return;
    }
    // Submenus and tooltips of Firefox itself stay hidden as well.
    event.preventDefault();
    if (popup.id === "contentAreaContextMenu") this.contextMenu();
  }

  contextMenu() {
    const data = this.win.nsContextMenu?.contentData?.context ?? this.win.gContextMenuContentData?.context ?? {};
    const browser = this.gBrowser.selectedBrowser, items = [];
    const add = (label, run, enabled = true) => items.push({ label, enabled, selected: false, run });
    const copy = text => {
      Cc["@mozilla.org/widget/clipboardhelper;1"].getService(Ci.nsIClipboardHelper).copyString(text);
      this.copied();
    };
    const link = data.linkURL ?? data.linkHref, image = data.mediaURL;
    if (link && /^https?:/i.test(link)) {
      add("Open link in new tab", () => this.open(link, true));
      add("Copy link", () => copy(link));
    }
    if (image && /^https?:/i.test(image)) add("Copy media address", () => copy(image));
    if (data.isTextSelected || data.selectionInfo?.text) add("Copy", () => this.win.goDoCommand("cmd_copy"));
    add("Back", () => browser.goBack(), browser.canGoBack);
    add("Forward", () => browser.goForward(), browser.canGoForward);
    add("Reload", () => browser.reload());
    this.showMenu(items);
  }

  showMenu(items, dismiss) {
    this.menu = items ? { items, dismiss } : null;
    this.sendText({
      type: "menu", x: this.menuAt.x, y: this.menuAt.y,
      items: (items ?? []).map(({ label, enabled, selected }) => ({ label, enabled, selected })),
    });
  }

  choose(index) {
    const menu = this.menu;
    this.menu = null;
    const item = menu?.items[index];
    if (item?.enabled) item.run();
    else menu?.dismiss?.();
  }
}
