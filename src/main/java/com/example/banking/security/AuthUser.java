package com.example.banking.security;

import java.security.Principal;
import java.util.Objects;

public final class AuthUser implements Principal {

    private final Long id;

    public AuthUser(Long id) {
        this.id = Objects.requireNonNull(id, "id");
    }

    public Long getId() {
        return id;
    }

    @Override
    public String getName() {
        return id.toString();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof AuthUser)) {
            return false;
        }
        return id.equals(((AuthUser) other).id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return "AuthUser{id=" + id + '}';
    }
}
