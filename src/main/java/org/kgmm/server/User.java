package org.kgmm.server;

record User(String username, String passwordHash, Role role) {
}