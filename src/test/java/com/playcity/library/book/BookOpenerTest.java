package com.playcity.library.book;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookOpenerTest {

    @Test
    void opensTheResolvedItemAfterTheCallerPreparation() {
        List<String> events = new ArrayList<>();
        AtomicReference<ItemStack> opened = new AtomicReference<>();
        Player player = player(opened, events);
        ItemStack item = new FakeItemStack();

        boolean result = BookOpener.open(player, Optional.of(item), () -> events.add("prepare"));

        assertTrue(result);
        assertSame(item, opened.get());
        assertEquals(List.of("prepare", "open"), events);
    }

    @Test
    void emptyLookupDoesNotPrepareOrOpen() {
        List<String> events = new ArrayList<>();
        AtomicReference<ItemStack> opened = new AtomicReference<>();

        boolean result = BookOpener.open(player(opened, events), Optional.empty(),
                () -> events.add("prepare"));

        assertFalse(result);
        assertTrue(events.isEmpty());
        assertNull(opened.get());
    }

    private static Player player(AtomicReference<ItemStack> opened, List<String> events) {
        return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("openBook")) {
                        opened.set((ItemStack) args[0]);
                        events.add("open");
                    }
                    if (method.getName().equals("toString")) {
                        return "PlayerTestProxy";
                    }
                    if (method.getName().equals("hashCode")) {
                        return System.identityHashCode(proxy);
                    }
                    if (method.getName().equals("equals")) {
                        return proxy == args[0];
                    }
                    return null;
                });
    }

    private static final class FakeItemStack extends ItemStack {
        private FakeItemStack() {
            super();
        }
    }
}
