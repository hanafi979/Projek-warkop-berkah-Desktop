package com.warkop.desktop;

import java.util.Optional;

public interface SessionCredentialStore {
    Optional<StoredSession> read();
    void write(StoredSession session);
    void clear();
}
