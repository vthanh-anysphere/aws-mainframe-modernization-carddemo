package com.carddemo.modernization.transactiontypelist.adapter.jdbc;

/** Connection settings for the list screen's store; the caller reads them from configuration and the environment, never from a file. */
public record TypeListDbSettings(String url, String user, String password) {

    @Override
    public String toString() {
        return "TypeListDbSettings[url=" + url + ", user=" + user + "]";
    }
}
