package dev.vibe.account;

import dev.vibe.fabric.VibeFabric;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.User;
import net.minecraft.client.main.GameConfig;

public final class FabricAccounts {
    private static volatile User launcherUser;
    private static final Object VAULT_LOCK = new Object();
    private static volatile long revision;
    private static CookieFolderImporter cookies;
    private static ScheduledExecutorService cookieWorker;
    private final Path vaultDirectory;
    private final AccountStore store;
    private AutoLoginPreference selection;
    private final List<Account> accounts;
    private long loadedRevision;

    public FabricAccounts(Path directory) throws IOException {
        vaultDirectory = directory;
        store = new AccountStore(directory);
        accounts = new ArrayList<>();
        synchronized (VAULT_LOCK) {
            reload();
            removeExpiredTokens(System.currentTimeMillis());
        }
    }

    public static Path directory() { return VibeFabric.DIRECTORY.resolve("accounts"); }
    public static Path cookieDirectory() { return directory().resolve("cookies"); }
    public static User launcherUser() { return launcherUser; }
    public List<Account> accounts() { synchronized (VAULT_LOCK) { return List.copyOf(accounts); } }
    public boolean refresh() throws IOException { return refresh(System.currentTimeMillis()); }

    boolean refresh(long now) throws IOException {
        synchronized (VAULT_LOCK) {
            if (loadedRevision == revision && accounts.stream().noneMatch(account -> account.isAccessTokenExpired(now))) {
                return false;
            }
            reload();
            removeExpiredTokens(now);
            return true;
        }
    }

    private void reload() throws IOException {
        var current = store.load();
        selection = new AutoLoginPreference(vaultDirectory);
        accounts.clear();
        accounts.addAll(current);
        loadedRevision = revision;
    }

    private void removeExpiredTokens(long now) throws IOException {
        var expired = accounts.stream().filter(account -> account.isAccessTokenExpired(now)).toList();
        if (!expired.isEmpty()) removeAccounts(expired);
    }

    public static synchronized CookieFolderImporter cookieImporter() {
        if (cookies == null) cookies = new CookieFolderImporter(cookieDirectory(),
                jar -> new MicrosoftLogin().fromCookies(jar, ignored -> {}).account,
                account -> new FabricAccounts(directory()).saveImported(account));
        return cookies;
    }

    public static synchronized void startCookieImporter() {
        if (cookieWorker != null) return;
        cookieWorker = Executors.newSingleThreadScheduledExecutor(r -> {
            var thread = new Thread(r, "Vibe cookie importer");
            thread.setDaemon(true);
            return thread;
        });
        cookieWorker.scheduleWithFixedDelay(cookieImporter()::scan, 0, 2, TimeUnit.SECONDS);
    }

    public static synchronized void stopCookieImporter() {
        if (cookieWorker != null) cookieWorker.shutdownNow();
        cookieWorker = null;
    }
    public boolean selected(Account account) { synchronized (VAULT_LOCK) { return selection.matches(account); } }

    public Account addOffline(String name) throws IOException { return save(Account.offline(name)); }

    public Account save(Account account) throws IOException {
        saveImported(account);
        return account;
    }

    private boolean saveImported(Account account) throws IOException {
        synchronized (VAULT_LOCK) {
            if (account.isAccessTokenExpired(System.currentTimeMillis())) throw new IOException("The Minecraft access token has expired.");
            reload();
            List<Account> next = new ArrayList<>(accounts);
            int slot = -1;
            for (int i = 0; i < next.size(); i++) {
                if (next.get(i).sameIdentity(account)) {
                    slot = i;
                    break;
                }
            }
            if (slot < 0) next.add(account);
            else next.set(slot, account);
            store.save(next);
            accounts.clear();
            accounts.addAll(next);
            loadedRevision = ++revision;
            return slot < 0;
        }
    }

    public void select(Account account) throws IOException {
        synchronized (VAULT_LOCK) {
            refresh();
            if (account != null && accounts.stream().noneMatch(account::sameIdentity)) {
                throw new IllegalArgumentException("Only a saved profile can be selected here.");
            }
            selection.set(account);
            loadedRevision = ++revision;
        }
    }

    public void remove(Account account) throws IOException {
        synchronized (VAULT_LOCK) {
            reload();
            var existing = accounts.stream().filter(account::sameIdentity).findFirst().orElse(null);
            if (existing != null) removeAccounts(List.of(existing));
        }
    }

    private void removeAccounts(List<Account> removed) throws IOException {
        List<Account> next = new ArrayList<>(accounts);
        next.removeAll(removed);
        // Microsoft and token entries for the same Minecraft profile use the same UUID.
        for (var uuid : removed.stream().map(Account::getUuid).distinct().toList()) {
            if (next.stream().noneMatch(other -> other.getUuid().equals(uuid))) AccountPackCache.delete(vaultDirectory, uuid);
        }
        if (removed.stream().anyMatch(selection::matches)) selection.set(null);
        store.save(next);
        accounts.removeAll(removed);
        loadedRevision = ++revision;
    }

    /**
     * Resolve the profile before Minecraft constructs its authentication, skin and social services.
     * The launcher identity is also the fallback when the profile store cannot be read.
     */
    public static GameConfig selectStartupProfile(GameConfig config) {
        launcherUser = config.user.user;
        String selection = dev.vibe.launcher.LauncherBridge.read(
                net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().toFile()).getProperty("selectedUuid", "");
        return selectStartupProfile(directory(), config, selection);
    }

    static GameConfig selectStartupProfile(Path directory, GameConfig config) {
        return selectStartupProfile(directory, config, "");
    }

    private static GameConfig selectStartupProfile(Path directory, GameConfig config, String launcherUuid) {
        try {
            var accounts = new FabricAccounts(directory);
            Optional<Account> launcherSelection = launcherUuid.isEmpty() ? Optional.empty()
                    : accounts.accounts.stream().filter(account -> account.getUuid().toString().equalsIgnoreCase(launcherUuid)).findFirst();
            for (Account account : accounts.accounts) {
                if (launcherSelection.isPresent() ? account != launcherSelection.get() : !accounts.selected(account)) continue;
                User user = accounts.resolveUser(account);
                return new GameConfig(new GameConfig.UserData(user, config.user.proxy), config.display,
                        config.location, config.game, config.quickPlay);
            }
        } catch (IOException | UncheckedIOException error) {
            VibeFabric.LOGGER.warn("Could not load the saved Vibe profile. Using the launcher account.");
        }
        return config;
    }

    public User resolveUser(Account account) throws IOException {
        if (!account.isOnline()) {
            return new User(account.getName(), account.getUuid(), "0", Optional.empty(), Optional.empty());
        }
        var auth = new MicrosoftLogin();
        MicrosoftLogin.Result result = account.isToken()
                ? auth.fromAccessToken(account.token(), ignored -> { })
                : auth.refresh(account, updated -> {
                    try { save(updated); }
                    catch (IOException error) { throw new UncheckedIOException(error); }
                }, ignored -> { });
        return user(result);
    }

    public static User user(MicrosoftLogin.Result result) {
        return new User(result.account.getName(), result.account.getUuid(), result.accessToken(), Optional.empty(), Optional.empty());
    }
}
