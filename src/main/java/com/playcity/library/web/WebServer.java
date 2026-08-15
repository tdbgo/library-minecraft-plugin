package com.playcity.library.web;

import com.playcity.library.storage.LibraryStorage;

import java.util.logging.Logger;

/** 현재 릴리스에서 웹 기능이 구현되지 않았음을 기록하는 비활성 어댑터. */
public final class WebServer {

    private final Logger logger;
    private final LibraryStorage storage;
    private final int port;

    public WebServer(Logger logger, LibraryStorage storage, int port) {
        this.logger = logger;
        this.storage = storage;
        this.port = port;
    }

    public void start() {
        // 임베디드 웹 서버는 현재 릴리스에서 제공하지 않는다.
        logger.info("웹 서버는 아직 구현되지 않았습니다 (web.enabled=true, port=" + port + ").");
    }

    public void stop() {
        // 현재 릴리스에서는 정리할 웹 서버 리소스가 없다.
    }
}
