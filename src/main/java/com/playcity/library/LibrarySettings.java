package com.playcity.library;

import com.playcity.library.book.TakeoutPolicy;
import org.bukkit.configuration.file.FileConfiguration;

/** config.yml에서 로드하는 플러그인 설정 스냅샷. */
public record LibrarySettings(
        String storageMethod,
        String defaultCategory,
        int maxTitleLength,
        int perAuthorLimit,
        TakeoutPolicy defaultTakeout,
        int scanIntervalTicks,
        boolean useWorldGuard,
        int buildingMaxVolume,
        int buildingMaxChunks,
        int buildingMaxHeight,
        int buildingMaxSpaces,
        String isbnPrefix,
        int isbnPadWidth,
        boolean experienceEnabled,
        boolean entryNoticeEnabled,
        int entryNoticeCooldownSeconds,
        boolean emptyLecternBrowseEnabled,
        boolean webEnabled,
        int webPort
) {
    public static LibrarySettings fromConfig(FileConfiguration c) {
        return new LibrarySettings(
                c.getString("storage.method", "sqlite"),
                c.getString("publish.default-category", "general"),
                Math.max(1, c.getInt("publish.max-title-length", 32)),
                Math.max(0, c.getInt("publish.per-author-limit", 0)),
                TakeoutPolicy.parse(c.getString("takeout.default-policy", "ALLOW")),
                Math.max(20, c.getInt("takeout.scan-interval-ticks", 40)),
                c.getBoolean("region.use-worldguard", false),
                Math.max(64, c.getInt("region.building.max-volume", 20000)),
                Math.max(1, c.getInt("region.building.max-chunks", 64)),
                Math.max(4, c.getInt("region.building.max-height", 128)),
                Math.max(1, c.getInt("region.building.max-spaces", 128)),
                c.getString("isbn.prefix", "LIB-"),
                Math.max(1, c.getInt("isbn.pad-width", 6)),
                c.getBoolean("experience.enabled", true),
                c.getBoolean("experience.entry-notice.enabled", true),
                Math.max(0, c.getInt("experience.entry-notice.cooldown-seconds", 300)),
                c.getBoolean("experience.empty-lectern-opens-browse", true),
                c.getBoolean("web.enabled", false),
                c.getInt("web.port", 8085)
        );
    }
}
