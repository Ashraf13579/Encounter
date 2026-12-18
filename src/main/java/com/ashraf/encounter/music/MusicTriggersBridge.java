package com.ashraf.encounter.music;

import com.ashraf.encounter.Encounter;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.fml.ModList;

/**
 * Optional link to Ashraf's Music Triggers mod (D39, D51), the way WMD's {@code MusicTriggersHook} does it: reflection only, no build
 * dependency either way, every call does nothing when Music Triggers is absent. Server thread only. Event names: {@link MusicNames}.
 * Every event goes to a known list of players ({@code fireEventFor}); an empty list sends nothing (never "everyone").
 * {@link #sink} is a seam: GameTests swap in a recorder to check which names reach which players.
 */
public final class MusicTriggersBridge {
    private MusicTriggersBridge() {}

    /** Where events go. The default talks to Music Triggers by reflection. */
    public interface Sink {
        void register(String name);
        void fireFor(ServerLevel level, String name, BlockPos pos, Collection<UUID> players);
        boolean live();
    }

    public static volatile Sink sink = new Reflective();

    public static boolean live() { return sink.live(); }

    public static void register(Collection<String> names) {
        if (!sink.live()) return;
        for (String n : names) sink.register(n);
    }

    /** Fires {@code name} for exactly these players (none = nothing is sent). */
    public static void fireFor(ServerLevel level, String name, BlockPos pos, Collection<UUID> players) {
        if (level == null || players == null || players.isEmpty() || !sink.live()) return;
        sink.fireFor(level, name, pos, List.copyOf(players));
    }

    /** The real link: looks the API up once. */
    static final class Reflective implements Sink {
        private boolean looked;
        private Method fireFor, register;

        private boolean ready() {
            if (!looked) {
                looked = true;
                if (ModList.get() != null && ModList.get().isLoaded("musictriggers")) {
                    try {
                        Class<?> api = Class.forName("com.ashraf.musictriggers.api.MusicTriggersApi");
                        fireFor = api.getMethod("fireEventFor", ServerLevel.class, String.class, BlockPos.class, Collection.class);
                        register = api.getMethod("registerEvent", String.class);
                        Encounter.LOG.info("Music Triggers found: Encounter sends its boss, party and alignment music events");
                    } catch (ReflectiveOperationException | LinkageError e) {
                        Encounter.LOG.warn("Music Triggers is installed but its API (fireEventFor, registerEvent; 18 Nov or newer) was not found; no music events from Encounter", e);
                    }
                }
            }
            return fireFor != null;
        }

        private void broken(String what, Exception e) {
            Encounter.LOG.warn("Music Triggers call {} failed; Encounter stops sending music events", what, e);
            fireFor = null;
            register = null;
        }

        @Override
        public boolean live() { return ready(); }

        @Override
        public void register(String name) {
            if (!ready()) return;
            try {
                register.invoke(null, name);
            } catch (ReflectiveOperationException | RuntimeException e) {
                broken("registerEvent " + name, e);
            }
        }

        @Override
        public void fireFor(ServerLevel level, String name, BlockPos pos, Collection<UUID> players) {
            if (!ready()) return;
            try {
                fireFor.invoke(null, level, name, pos, players);
                Encounter.LOG.debug("Music Triggers event {} for {} player(s)", name, players.size());
            } catch (ReflectiveOperationException | RuntimeException e) {
                broken(name, e);
            }
        }
    }
}
