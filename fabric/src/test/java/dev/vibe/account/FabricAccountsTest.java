package dev.vibe.account;

import java.net.Proxy;
import java.nio.file.Files;
import java.util.List;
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

    @Test public void deletingAProfileRemovesOnlyItsCachedServerPacks() throws Exception {
        var directory = temporary.getRoot().toPath();
        var vault = new FabricAccounts(directory);
        var removed = vault.addOffline("First");
        var kept = vault.addOffline("Second");
        var removedCache = AccountPackCache.folder(directory, removed.getUuid());
        var keptCache = AccountPackCache.folder(directory, kept.getUuid());
        Files.writeString(Files.createDirectories(removedCache.resolve("pack-id")).resolve("archive"), "first");
        Files.writeString(Files.createDirectories(keptCache).resolve("log.json"), "second");

        vault.remove(removed);

        assertFalse(Files.exists(removedCache));
        assertEquals("second", Files.readString(keptCache.resolve("log.json")));
        assertEquals(kept.getUuid(), new FabricAccounts(directory).accounts().getFirst().getUuid());
    }

    @Test public void expiredAccessTokensAreRemovedFromTheVaultWhenItOpens() throws Exception {
        var directory = temporary.getRoot().toPath();
        var expired = Account.token("ExpiredToken", UUID.randomUUID(), MinecraftTokenTest.jwt("{\"exp\":1}"));
        var unknown = Account.token("UnknownExpiry", UUID.randomUUID(), MinecraftTokenTest.jwt("{}"));
        var offline = Account.offline("OfflinePlayer");
        var store = new AccountStore(directory);
        store.save(List.of(expired, unknown, offline));
        new AutoLoginPreference(directory).set(expired);
        var cache = AccountPackCache.folder(directory, expired.getUuid());
        Files.writeString(Files.createDirectories(cache).resolve("pack"), "cached");

        var vault = new FabricAccounts(directory);
        var expected = List.of("UnknownExpiry", "OfflinePlayer");
        assertEquals(expected, vault.accounts().stream().map(Account::getName).toList());
        assertEquals(expected, store.load().stream().map(Account::getName).toList());
        assertFalse(new AutoLoginPreference(directory).matches(expired));
        assertFalse(Files.exists(cache));
    }

    @Test public void openVaultRemovesTokenAtExpiryAndKeepsSharedProfileCache() throws Exception {
        var directory = temporary.getRoot().toPath();
        var vault = new FabricAccounts(directory);
        var id = UUID.randomUUID();
        long expiry = System.currentTimeMillis() / 1000 + 3600;
        var token = vault.save(Account.token("TokenPlayer", id, MinecraftTokenTest.jwt("{\"exp\":" + expiry + "}")));
        var microsoft = vault.save(new Account("MicrosoftPlayer", id, "synthetic-refresh"));
        new FabricAccounts(directory).select(token);
        var cache = AccountPackCache.folder(directory, id);
        Files.writeString(Files.createDirectories(cache).resolve("pack"), "cached");

        vault.refresh(token.getTokenExpiry() - 1);
        assertTrue(vault.accounts().stream().anyMatch(token::sameIdentity));
        assertTrue(vault.selected(token));
        assertTrue(vault.refresh(token.getTokenExpiry()));
        assertFalse(vault.refresh(token.getTokenExpiry()));
        assertTrue(vault.accounts().getFirst().sameIdentity(microsoft));
        assertEquals(1, vault.accounts().size());
        assertFalse(new AutoLoginPreference(directory).matches(token));
        assertTrue(Files.exists(cache.resolve("pack")));
    }
}
