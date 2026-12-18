package dev.vibe.account;

import java.net.Proxy;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.client.User;
import net.minecraft.client.main.GameConfig;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class FabricAccountsTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();

    @Test public void selectedProfileSurvivesReopeningAndUsesNativeStartupConfig() throws Exception {
        var directory = temporary.getRoot().toPath();
        var vault = new FabricAccounts(directory);
        var profile = vault.addOffline("TestProfile");
        vault.select(profile);

        var launcher = new User("Launcher", UUID.randomUUID(), "0", Optional.empty(), Optional.empty());
        var config = new GameConfig(new GameConfig.UserData(launcher, Proxy.NO_PROXY), null, null, null, null);
        GameConfig updated = FabricAccounts.selectStartupProfile(directory, config);
        assertEquals("TestProfile", updated.user.user.getName());
        assertEquals(profile.getUuid(), updated.user.user.getProfileId());
        assertSame(config.user.proxy, updated.user.proxy);

        var reopened = new FabricAccounts(directory);
        var stored = reopened.accounts().getFirst();
        assertTrue(reopened.selected(stored));
        reopened.remove(stored);
        assertSame(config, FabricAccounts.selectStartupProfile(directory, config));
    }

    @Test public void backgroundImportAndOpenManagerMergeSavedProfiles() throws Exception {
        var directory = temporary.getRoot().toPath();
        var openManager = new FabricAccounts(directory);
        var importer = new FabricAccounts(directory);
        importer.addOffline("First");
        openManager.addOffline("Second");
        assertTrue(importer.refresh());
        assertEquals(java.util.List.of("First", "Second"), importer.accounts().stream().map(Account::getName).toList());
    }
}
