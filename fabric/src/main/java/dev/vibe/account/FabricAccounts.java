package dev.vibe.account;

import dev.vibe.fabric.VibeFabric;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.User;
import net.minecraft.client.main.GameConfig;

public final class FabricAccounts {
    private static volatile User launcherUser;
    private final AccountStore store;
    private final AutoLoginPreference selection;
    private final List<Account> accounts;

    public FabricAccounts(Path directory) throws IOException {
        store = new AccountStore(directory);
        selection = new AutoLoginPreference(directory);
        accounts = new ArrayList<>(store.load());
    }

    public static Path directory() { return VibeFabric.DIRECTORY.resolve("accounts"); }
    public static Path cookieDirectory() { return directory().resolve("cookies"); }
    public static User launcherUser() { return launcherUser; }
    public List<Account> accounts() { return List.copyOf(accounts); }
    public boolean selected(Account account) { return selection.matches(account); }

    public Account addOffline(String name) throws IOException { return save(Account.offline(name)); }

    public Account save(Account account) throws IOException {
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
        return account;
    }

    public void select(Account account) throws IOException {
        if (account != null && accounts.stream().noneMatch(account::sameIdentity)) {
            throw new IllegalArgumentException("Only a saved profile can be selected here.");
        }
        selection.set(account);
    }

    public void remove(Account account) throws IOException {
        if (!accounts.contains(account)) return;
        List<Account> next = new ArrayList<>(accounts);
        next.remove(account);
        if (selected(account)) selection.set(null);
        store.save(next);
        accounts.remove(account);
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
