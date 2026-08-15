package com.playcity.library.region;

import org.bukkit.block.Block;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 서가(Lectern↔ISBN) 바인딩을 메모리에 캐시한다. Lectern 우클릭은 매우 빈번하므로
 * 조회는 캐시에서 O(1)로 처리하고, 변경만 비동기로 DB에 반영한다.
 */
public final class ShelfService {

    private final Map<String, String> byKey = new ConcurrentHashMap<>(); // key -> isbn

    public void replaceAll(List<Shelf> shelves) {
        byKey.clear();
        if (shelves != null) {
            for (Shelf s : shelves) {
                byKey.put(s.key(), s.isbn());
            }
        }
    }

    public void put(String world, int x, int y, int z, String isbn) {
        byKey.put(Shelf.key(world, x, y, z), isbn);
    }

    public void remove(String world, int x, int y, int z) {
        byKey.remove(Shelf.key(world, x, y, z));
    }

    public Optional<String> isbnAt(Block block) {
        String key = Shelf.key(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
        return Optional.ofNullable(byKey.get(key));
    }
}
