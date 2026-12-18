package com.carddemo.modernization.transactiontypeupdate.adapter.jdbc;

/** Connection settings of the CTTU store; the password comes from the environment, never from a file. */
public record TypeUpdateDbSettings(String url, String user, String password) {

    @Override
    public String toString() {
        return "TypeUpdateDbSettings[url=" + url + ", user=" + user + "]";
    }
}
