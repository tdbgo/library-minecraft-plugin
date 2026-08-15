package com.playcity.library;

import com.playcity.library.book.BookItemFactory;
import com.playcity.library.book.BookService;
import com.playcity.library.book.Isbn;
import com.playcity.library.command.LibraryCommand;
import com.playcity.library.gui.BrowseGui;
import com.playcity.library.gui.BrowseListener;
import com.playcity.library.listener.LecternListener;
import com.playcity.library.listener.LibraryVisitListener;
import com.playcity.library.listener.RegionWarmupListener;
import com.playcity.library.listener.TakeoutListener;
import com.playcity.library.region.BuildingMask;
import com.playcity.library.region.EnclosureScanner;
import com.playcity.library.region.LibraryRegion;
import com.playcity.library.region.RegionService;
import com.playcity.library.region.RegionType;
import com.playcity.library.region.Shelf;
import com.playcity.library.region.ShelfService;
import com.playcity.library.storage.LibraryStorage;
import com.playcity.library.storage.StorageFactory;
import com.playcity.library.storage.StorageSnapshot;
import com.playcity.library.storage.StorageType;
import com.playcity.library.web.WebServer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Objects;
import java.util.logging.Level;

public final class LibraryPlugin extends JavaPlugin {

    private LibrarySettings settings;
    private LibraryStorage storage;
    private BookService bookService;
    private RegionService regionService;
    private ShelfService shelfService;
    private BookItemFactory itemFactory;
    private BrowseGui browseGui;
    private TakeoutListener takeoutListener;
    private WebServer webServer;
    private volatile boolean storageMigrationLocked;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.settings = LibrarySettings.fromConfig(getConfig());

        if (!setupStorage()) {
            getLogger().severe("저장소 초기화 실패로 Library를 비활성화합니다. config.yml의 DB 설정을 확인하세요.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        this.itemFactory = new BookItemFactory(this);
        this.bookService = new BookService(this, storage, itemFactory);
        this.regionService = new RegionService();
        this.shelfService = new ShelfService();
        this.browseGui = new BrowseGui(this);
        loadRegionsAsync();
        loadShelvesAsync();

        LibraryCommand command = new LibraryCommand(this);
        Objects.requireNonNull(getCommand("library"), "command 'library' not registered in plugin.yml")
                .setExecutor(command);
        getCommand("library").setTabCompleter(command);

        this.takeoutListener = new TakeoutListener(this, itemFactory);
        getServer().getPluginManager().registerEvents(takeoutListener, this);
        getServer().getPluginManager().registerEvents(new LecternListener(this, shelfService), this);
        getServer().getPluginManager().registerEvents(new BrowseListener(this, browseGui), this);
        getServer().getPluginManager().registerEvents(new RegionWarmupListener(this), this);
        getServer().getPluginManager().registerEvents(new LibraryVisitListener(this), this);
        takeoutListener.startScanner(settings.scanIntervalTicks());

        if (settings.webEnabled()) {
            this.webServer = new WebServer(getLogger(), storage, settings.webPort());
            this.webServer.start();
        }

        getLogger().info("Library 활성화 완료.");
    }

    @Override
    public void onDisable() {
        if (takeoutListener != null) {
            takeoutListener.stopScanner();
        }
        if (webServer != null) {
            webServer.stop();
        }
        if (storage != null) {
            storage.close();
        }
    }

    private boolean setupStorage() {
        Isbn isbn = new Isbn(settings.isbnPrefix(), settings.isbnPadWidth());
        try {
            StorageType type = StorageType.parse(settings.storageMethod());
            LibraryStorage selected = StorageFactory.create(
                    type, getConfig(), getDataFolder(), getLogger(), isbn);
            selected.initialize();
            this.storage = selected;
            return true;
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "저장소 초기화 실패", e);
            return false;
        }
    }

    /**
     * 현재 저장소의 전체 데이터를 대상 저장소로 복사하고 검증한다.
     * 성공하면 config의 storage.method만 전환하며, 현재 프로세스는 쓰기 잠금 상태로 재시작을 기다린다.
     */
    public void migrateStorage(StorageType targetType, boolean overwrite, CommandSender feedback) {
        if (storageMigrationLocked) {
            feedback.sendMessage(Component.text("이미 마이그레이션 중이거나 재시작을 기다리고 있습니다.",
                    NamedTextColor.RED));
            return;
        }
        if (storage == null || !storage.isReady()) {
            feedback.sendMessage(Component.text("현재 저장소가 준비되지 않았습니다.", NamedTextColor.RED));
            return;
        }
        if (storage.type() == targetType) {
            feedback.sendMessage(Component.text("현재 저장소와 대상 저장소가 같습니다: "
                    + targetType.configValue(), NamedTextColor.RED));
            return;
        }

        storageMigrationLocked = true;
        storage.setWritesAllowed(false);
        StorageType sourceType = storage.type();
        feedback.sendMessage(Component.text("저장소 쓰기를 잠그고 " + sourceType.configValue()
                + " → " + targetType.configValue() + " 마이그레이션을 시작합니다.", NamedTextColor.YELLOW));

        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            LibraryStorage target = null;
            try {
                StorageSnapshot source = storage.exportSnapshot();
                Isbn isbn = new Isbn(settings.isbnPrefix(), settings.isbnPadWidth());
                target = StorageFactory.create(
                        targetType, getConfig(), getDataFolder(), getLogger(), isbn);
                target.initialize();
                target.importSnapshot(source, overwrite);
                StorageSnapshot copied = target.exportSnapshot();

                String sourceDigest = source.digest();
                String targetDigest = copied.digest();
                if (!source.summary().equals(copied.summary()) || !sourceDigest.equals(targetDigest)) {
                    throw new IllegalStateException("복사 검증 불일치: source={" + source.summary()
                            + "}, target={" + copied.summary() + "}");
                }

                Bukkit.getScheduler().runTask(this, () -> {
                    getConfig().set("storage.method", targetType.configValue());
                    saveConfig();
                    feedback.sendMessage(Component.text("마이그레이션 및 검증 완료: " + source.summary(),
                            NamedTextColor.GREEN));
                    feedback.sendMessage(Component.text("SHA-256: " + sourceDigest, NamedTextColor.GRAY));
                    feedback.sendMessage(Component.text("storage.method를 " + targetType.configValue()
                            + "로 변경했습니다. 지금 서버를 재시작하세요. 재시작 전까지 쓰기는 잠겨 있습니다.",
                            NamedTextColor.YELLOW));
                });
            } catch (Exception e) {
                getLogger().log(Level.SEVERE, "저장소 마이그레이션 실패", e);
                Bukkit.getScheduler().runTask(this, () -> {
                    storage.setWritesAllowed(true);
                    storageMigrationLocked = false;
                    feedback.sendMessage(Component.text("마이그레이션 실패: " + e.getMessage(),
                            NamedTextColor.RED));
                    feedback.sendMessage(Component.text("원본 저장소 쓰기 잠금을 해제했습니다.",
                            NamedTextColor.GRAY));
                });
            } finally {
                if (target != null) {
                    target.close();
                }
            }
        });
    }

    private void loadRegionsAsync() {
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            try {
                List<LibraryRegion> loaded = storage.loadRegions();
                Bukkit.getScheduler().runTask(this, () -> {
                    regionService.replaceAll(loaded);
                    rescanBuildings(loaded); // BUILDING 공간 계층을 재판정(메인 스레드)
                });
            } catch (Exception e) {
                getLogger().log(Level.WARNING, "도서관 영역 로드 실패", e);
            }
        });
    }

    /**
     * BUILDING 영역들의 내부 공기 집합을 seed에서 재판정한다.
     * 한 틱에 몰아서 하면 시작 시 프리즈가 생기므로 <b>틱당 한 건물씩</b> 분산 처리한다.
     * seed 청크가 로드되지 않은 건물은 건너뛰고(AABB 폴백), 로드된 것만 정밀 판정한다.
     */
    private void rescanBuildings(List<LibraryRegion> regions) {
        List<LibraryRegion> buildings = new java.util.ArrayList<>();
        for (LibraryRegion r : regions) {
            if (r.type() == RegionType.BUILDING) {
                buildings.add(r);
            }
        }
        scanBuildingSpread(buildings, 0);
    }

    private void scanBuildingSpread(List<LibraryRegion> buildings, int index) {
        if (index >= buildings.size() || !isEnabled()) {
            return;
        }
        LibraryRegion r = buildings.get(index);
        World world = Bukkit.getWorld(r.world());
        if (world != null && world.isChunkLoaded(r.seedX() >> 4, r.seedZ() >> 4)) {
            EnclosureScanner.ScanResult scan = scanBuilding(world, r.seedX(), r.seedY(), r.seedZ());
            if (scan.ready()) {
                regionService.setMask(r.name(), scan.mask());
            } else {
                getLogger().fine("도서관 영역 재판정 보류: " + r.name() + " - " + scan.reason());
            }
        }
        // 다음 건물은 다음 틱에 — 틱당 최대 한 건물만 스캔.
        Bukkit.getScheduler().runTask(this, () -> scanBuildingSpread(buildings, index + 1));
    }

    /**
     * 지연 재스캔: 플레이어가 건물 경계에 진입했는데 아직 정밀 마스크가 없을 때 호출된다.
     * (메인 스레드) seed 청크가 로드된 BUILDING만 스캔하고, 성공 시 마스크를 등록한다.
     *
     * @return 마스크가 활성화되었으면 true
     */
    public boolean warmupBuilding(LibraryRegion r) {
        if (r.type() != RegionType.BUILDING) {
            return false;
        }
        World world = Bukkit.getWorld(r.world());
        if (world == null || !world.isChunkLoaded(r.seedX() >> 4, r.seedZ() >> 4)) {
            return false;
        }
        EnclosureScanner.ScanResult scan = scanBuilding(world, r.seedX(), r.seedY(), r.seedZ());
        if (!scan.ready()) {
            return false;
        }
        regionService.setMask(r.name(), scan.mask());
        return true;
    }

    private void loadShelvesAsync() {
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            try {
                List<Shelf> loaded = storage.loadShelves();
                Bukkit.getScheduler().runTask(this, () -> shelfService.replaceAll(loaded));
            } catch (Exception e) {
                getLogger().log(Level.WARNING, "독서대 비치 정보 로드 실패", e);
            }
        });
    }

    // ── 명령어에서 호출하는 헬퍼 ───────────────────────────────

    /** 영역을 캐시에 즉시 반영하고 DB에 비동기 저장. */
    public void saveRegion(LibraryRegion region, CommandSender feedback) {
        regionService.put(region);
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            try {
                storage.saveRegion(region);
                Bukkit.getScheduler().runTask(this, () ->
                        feedback.sendMessage(Component.text("도서관 등록 완료: " + region.name())));
            } catch (Exception e) {
                Bukkit.getScheduler().runTask(this, () ->
                        feedback.sendMessage(Component.text("도서관 저장 실패: " + e.getMessage())));
            }
        });
    }

    /**
     * 플레이어가 서 있는 건물에서 문으로 연결된 중립 공간 계층을 판독해 BUILDING 영역으로 등록한다.
     * (메인 스레드에서 호출 — 블록 접근)
     */
    public void defineBuilding(Player player, String name) {
        Block feet = player.getLocation().getBlock();
        World world = feet.getWorld();
        EnclosureScanner.ScanResult result = scanBuilding(
                world, feet.getX(), feet.getY(), feet.getZ());

        if (!result.ready()) {
            player.sendMessage(Component.text(
                    "도서관 영역을 갱신하지 않았습니다: " + result.reason(), NamedTextColor.RED));
            player.sendMessage(Component.text(
                    "외벽·지붕, 로드된 청크, 스캔 상한을 확인하세요. 기존 영역은 유지됩니다.",
                    NamedTextColor.GRAY));
            return;
        }
        BuildingMask mask = result.mask();
        var hierarchy = result.hierarchy();
        LibraryRegion region = new LibraryRegion(
                name, world.getName(),
                mask.minX(), mask.minY(), mask.minZ(),
                mask.maxX(), mask.maxY(), mask.maxZ(),
                null, settings.defaultTakeout(),
                RegionType.BUILDING, feet.getX(), feet.getY(), feet.getZ());

        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            try {
                storage.saveRegion(region);
                Bukkit.getScheduler().runTask(this, () -> {
                    regionService.replaceBuildingIfReady(region, result);
                    player.sendMessage(Component.text(
                            "건물 도서관 등록 완료: " + name
                                    + " (root " + hierarchy.rootCellCount() + "칸 / 전체 " + mask.size()
                                    + "칸 / 공간 " + hierarchy.spaces().size() + " / 포털 "
                                    + hierarchy.portals().size() + " / 깊이 " + hierarchy.maxAccessDepth() + ")",
                            NamedTextColor.GREEN));
                });
            } catch (Exception e) {
                Bukkit.getScheduler().runTask(this, () -> player.sendMessage(Component.text(
                        "건물 저장 실패, 기존 영역 유지: " + e.getMessage(), NamedTextColor.RED)));
            }
        });
    }

    /** Existing-name rescan using the player's current position as the new root seed. */
    public void rescanBuilding(Player player, String name) {
        LibraryRegion existing = regionService.byName(name).orElse(null);
        if (existing == null) {
            player.sendMessage(Component.text("등록되지 않은 도서관: " + name, NamedTextColor.RED));
            return;
        }
        if (!existing.isBuilding()) {
            player.sendMessage(Component.text("BUILDING 방식으로 등록된 도서관만 재판정할 수 있습니다.",
                    NamedTextColor.RED));
            return;
        }
        if (!player.getWorld().getName().equals(existing.world())) {
            player.sendMessage(Component.text("도서관이 등록된 월드에서 실행하세요: " + existing.world(),
                    NamedTextColor.RED));
            return;
        }
        defineBuilding(player, existing.name());
    }

    private EnclosureScanner.ScanResult scanBuilding(World world, int x, int y, int z) {
        return EnclosureScanner.scan(world, x, y, z,
                settings.buildingMaxVolume(), settings.buildingMaxChunks(),
                settings.buildingMaxHeight(), settings.buildingMaxSpaces());
    }

    /** Lectern 블록에 열람 도서를 비치한다(캐시 즉시 반영 + DB 비동기 저장). */
    public void setShelf(Block lectern, String isbn, CommandSender feedback) {
        String world = lectern.getWorld().getName();
        int x = lectern.getX(), y = lectern.getY(), z = lectern.getZ();
        shelfService.put(world, x, y, z, isbn);
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            try {
                storage.setShelf(world, x, y, z, isbn);
                Bukkit.getScheduler().runTask(this, () ->
                        feedback.sendMessage(Component.text("독서대 비치 완료: " + isbn)));
            } catch (Exception e) {
                Bukkit.getScheduler().runTask(this, () ->
                        feedback.sendMessage(Component.text("독서대 비치 저장 실패: " + e.getMessage())));
            }
        });
    }

    public void clearShelf(Block lectern, CommandSender feedback) {
        String world = lectern.getWorld().getName();
        int x = lectern.getX(), y = lectern.getY(), z = lectern.getZ();
        shelfService.remove(world, x, y, z);
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            try {
                storage.clearShelf(world, x, y, z);
                Bukkit.getScheduler().runTask(this, () ->
                        feedback.sendMessage(Component.text("독서대 비치 해제 완료")));
            } catch (Exception e) {
                Bukkit.getScheduler().runTask(this, () ->
                        feedback.sendMessage(Component.text("독서대 비치 해제 실패: " + e.getMessage())));
            }
        });
    }

    /** 관리 행위를 감사 로그에 비동기 기록(실패해도 사용자 흐름에 영향 없음). */
    public void logAdmin(String action, String isbn, String actor, String detail) {
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            try {
                storage.logAdmin(action, isbn, actor, detail);
            } catch (Exception e) {
                getLogger().log(Level.FINE, "감사 로그 기록 실패: " + action, e);
            }
        });
    }

    public void removeRegion(String name, CommandSender feedback) {
        regionService.remove(name);
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            try {
                storage.deleteRegion(name);
                Bukkit.getScheduler().runTask(this, () ->
                        feedback.sendMessage(Component.text("도서관 삭제 완료: " + name)));
            } catch (Exception e) {
                Bukkit.getScheduler().runTask(this, () ->
                        feedback.sendMessage(Component.text("도서관 삭제 실패: " + e.getMessage())));
            }
        });
    }

    public void reloadAll() {
        reloadConfig();
        this.settings = LibrarySettings.fromConfig(getConfig());
        if (takeoutListener != null) {
            takeoutListener.startScanner(settings.scanIntervalTicks());
        }
        loadRegionsAsync();
        loadShelvesAsync();
    }

    // ── 접근자 ─────────────────────────────────────────────────

    public LibrarySettings settings() {
        return settings;
    }

    public BookService bookService() {
        return bookService;
    }

    public RegionService regionService() {
        return regionService;
    }

    public ShelfService shelfService() {
        return shelfService;
    }

    public BrowseGui browseGui() {
        return browseGui;
    }

    public StorageType activeStorageType() {
        return storage == null ? StorageType.parse(settings.storageMethod()) : storage.type();
    }

    public boolean isStorageMigrationLocked() {
        return storageMigrationLocked;
    }
}
