package com.dbcomponent.api;

import java.util.Objects;

public record DatabaseDescriptor(String id, String displayName, boolean fileBased, int defaultPort) {

    public DatabaseDescriptor {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(displayName, "displayName");
    }

    @Override
    public String toString() {
        return displayName;
    }
}
