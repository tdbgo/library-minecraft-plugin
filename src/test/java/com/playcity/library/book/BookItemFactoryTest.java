package com.playcity.library.book;

import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BookItemFactoryTest {

    @Test
    void createsWrittenBookWithAdventure5SafeMetadataAndPersistentIdentity() {
        MetaRecorder recorder = new MetaRecorder(List.of());
        FakeItemStack item = new FakeItemStack(recorder.meta());
        BookItemFactory factory = new BookItemFactory(plugin(), () -> item);
        Book book = new Book("LIB-000042", "도시 안내", UUID.randomUUID(), "Eddy_2", "안내", 3,
                TakeoutPolicy.READ_ONLY, BookStatus.PUBLISHED, Instant.EPOCH, Instant.EPOCH);

        ItemStack created = factory.createWrittenBook(book,
                List.of(new BookPage(1, "첫 페이지"), new BookPage(2, "&a둘째 페이지")));

        assertSame(item, created);
        assertSame(recorder.meta(), item.appliedMeta);
        assertEquals(Component.text("도시 안내"), recorder.title);
        assertEquals(Component.text("Eddy_2"), recorder.author);
        assertEquals(2, recorder.pages.size());
        assertEquals(1, recorder.addPagesCalls);
        assertEquals(0, recorder.replacePagesCalls);
        assertEquals("LIB-000042", recorder.persistentValues.get("isbn"));
        assertEquals(3, recorder.persistentValues.get("version"));
        assertEquals("READ_ONLY", recorder.persistentValues.get("takeout"));
        assertEquals(2, recorder.lore.size());
    }

    @Test
    void extractsAdventurePagesForPublishingAndRevision() {
        MetaRecorder recorder = new MetaRecorder(List.of(Component.text("첫째"), Component.text("둘째")));
        FakeItemStack item = new FakeItemStack(recorder.meta());
        BookItemFactory factory = new BookItemFactory(plugin(), () -> item);

        assertEquals(List.of("첫째", "둘째"), factory.extractPages(item));
    }

    @Test
    void failsFastWhenRuntimeDoesNotProvideBookMeta() {
        FakeItemStack item = new FakeItemStack(null);
        BookItemFactory factory = new BookItemFactory(plugin(), () -> item);
        Book book = new Book("LIB-000001", "제목", UUID.randomUUID(), "저자", "general", 1,
                TakeoutPolicy.ALLOW, BookStatus.PUBLISHED, Instant.EPOCH, Instant.EPOCH);

        assertThrows(IllegalStateException.class, () -> factory.createWrittenBook(book, List.of()));
        assertFalse(item.metaApplied);
    }

    @Test
    void testsRunAgainstPaper26BookMetaContract() throws Exception {
        assertSame(BookMeta.class, BookMeta.class.getMethod("pages", List.class).getReturnType());
    }

    private static Plugin plugin() {
        return (Plugin) Proxy.newProxyInstance(Plugin.class.getClassLoader(), new Class<?>[]{Plugin.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "namespace" -> "library";
                    case "getName" -> "Library";
                    case "toString" -> "LibraryTestPlugin";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> defaultValue(method.getReturnType());
                });
    }

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) {
            return null;
        }
        if (type == boolean.class) {
            return false;
        }
        if (type == char.class) {
            return '\0';
        }
        if (type == byte.class) {
            return (byte) 0;
        }
        if (type == short.class) {
            return (short) 0;
        }
        if (type == int.class) {
            return 0;
        }
        if (type == long.class) {
            return 0L;
        }
        if (type == float.class) {
            return 0F;
        }
        return 0D;
    }

    private static final class FakeItemStack extends ItemStack {
        private ItemMeta meta;
        private ItemMeta appliedMeta;
        private boolean metaApplied;

        private FakeItemStack(ItemMeta meta) {
            super();
            this.meta = meta;
        }

        @Override
        public ItemMeta getItemMeta() {
            return meta;
        }

        @Override
        public boolean setItemMeta(ItemMeta itemMeta) {
            this.meta = itemMeta;
            this.appliedMeta = itemMeta;
            this.metaApplied = true;
            return true;
        }
    }

    private static final class MetaRecorder {
        private final Map<String, Object> persistentValues = new HashMap<>();
        private final List<Component> sourcePages;
        private final BookMeta meta;
        private Component title;
        private Component author;
        private List<Component> pages = List.of();
        private List<Component> lore = List.of();
        private int addPagesCalls;
        private int replacePagesCalls;

        @SuppressWarnings("unchecked")
        private MetaRecorder(List<Component> sourcePages) {
            this.sourcePages = List.copyOf(sourcePages);
            PersistentDataContainer pdc = (PersistentDataContainer) Proxy.newProxyInstance(
                    PersistentDataContainer.class.getClassLoader(),
                    new Class<?>[]{PersistentDataContainer.class}, (proxy, method, args) -> {
                        if (method.getName().equals("set")) {
                            persistentValues.put(((NamespacedKey) args[0]).getKey(), args[2]);
                        }
                        return defaultValue(method.getReturnType());
                    });
            final BookMeta[] holder = new BookMeta[1];
            this.meta = (BookMeta) Proxy.newProxyInstance(BookMeta.class.getClassLoader(),
                    new Class<?>[]{BookMeta.class}, (proxy, method, args) -> {
                        String name = method.getName();
                        if (name.equals("getPersistentDataContainer")) {
                            return pdc;
                        }
                        if (name.equals("title") && args != null && args.length == 1) {
                            title = (Component) args[0];
                            return holder[0];
                        }
                        if (name.equals("author") && args != null && args.length == 1) {
                            author = (Component) args[0];
                            return holder[0];
                        }
                        if (name.equals("addPages")) {
                            addPagesCalls++;
                            pages = List.of((Component[]) args[0]);
                            return null;
                        }
                        if (name.equals("pages") && args != null && args.length == 1) {
                            replacePagesCalls++;
                            pages = List.copyOf((List<Component>) args[0]);
                            return holder[0];
                        }
                        if (name.equals("lore") && args != null && args.length == 1) {
                            lore = new ArrayList<>((List<Component>) args[0]);
                            return null;
                        }
                        if (name.equals("getPageCount")) {
                            return sourcePages.size();
                        }
                        if (name.equals("page") && args != null && args.length == 1) {
                            return sourcePages.get((Integer) args[0] - 1);
                        }
                        if (name.equals("toString")) {
                            return "BookMetaTestProxy";
                        }
                        if (name.equals("hashCode")) {
                            return System.identityHashCode(proxy);
                        }
                        if (name.equals("equals")) {
                            return proxy == args[0];
                        }
                        return defaultValue(method.getReturnType());
                    });
            holder[0] = meta;
        }

        private BookMeta meta() {
            return meta;
        }
    }
}
