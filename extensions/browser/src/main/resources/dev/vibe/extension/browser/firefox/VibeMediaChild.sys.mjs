/** Finds the video of a page, also inside the frames that streaming sites put their players in. */
export class VibeMediaChild extends JSWindowActorChild {
  receiveMessage({ name }) {
    const window = this.contentWindow;
    if (!window || !this.document) return null;
    const media = this.media();
    if (name === "Vibe:Toggle") {
      const target = media.find(m => !m.paused) ?? this.video(media)?.element ?? media[0];
      if (!target) return false;
      if (target.paused) target.play().catch(() => {});
      else target.pause();
      return true;
    }
    const video = this.video(media);
    if (!video) return null;
    const { element, rect } = video;
    // The picture without the black bars around it.
    const ratio = element.videoWidth / element.videoHeight;
    const width = Math.min(rect.width, rect.height * ratio), height = width / ratio;
    return {
      x: window.mozInnerScreenX + rect.x + (rect.width - width) / 2,
      y: window.mozInnerScreenY + rect.y + (rect.height - height) / 2,
      width, height, playing: !element.paused && !element.ended, area: rect.width * rect.height,
    };
  }

  /** Players in shadow roots count too. */
  media(root = this.document, found = [], depth = 0) {
    found.push(...root.querySelectorAll("video, audio"));
    if (depth < 4) for (const element of root.querySelectorAll("*")) {
      const shadow = element.openOrClosedShadowRoot;
      if (shadow && !element.isNativeAnonymous) this.media(shadow, found, depth + 1);
    }
    return found;
  }

  video(media) {
    let best = null;
    for (const element of media) {
      if (element.localName !== "video" || !element.videoWidth) continue;
      const rect = element.getBoundingClientRect();
      if (rect.width < 120 || rect.height < 68) continue;
      const score = rect.width * rect.height * (element.paused ? 1 : 4);
      if (!best || score > best.score) best = { element, rect, score };
    }
    return best;
  }
}
