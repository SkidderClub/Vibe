package dev.vibe.fabric.extension;

import dev.vibe.fabric.FriendRoster.Friend;

/** Optional friend appearance provider displayed by the Friend Editor. */
public interface FriendProfileProvider {
    String name(Friend friend);
    void cycle(Friend friend, boolean backwards);
}
