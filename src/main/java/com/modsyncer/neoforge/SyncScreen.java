package com.modsyncer.neoforge;

import com.modsyncer.Entry;
import com.modsyncer.Env;
import com.modsyncer.ModSyncer;
import com.modsyncer.client.Restart;
import com.modsyncer.client.Syncer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ResolvedServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerNameResolver;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.repository.PackRepository;

import java.io.File;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * NeoForge 1.21.x: pantalla entre «Unirse» y la conexión. Pide la lista al servidor, deja elegir los opcionales
 * (minimapas, shaders, cosméticos, resourcepacks), descarga y decide si hace falta reiniciar.
 */
public final class SyncScreen extends Screen {
    /** Direcciones que ya pasaron por aquí: la siguiente conexión a ellas va directa. */
    private static final Set<String> ALLOWED = new HashSet<>();
    private static final int MAX_OPTIONAL = 20;

    private final Screen parent;
    private final ServerAddress addr;
    private final ServerData data;
    private final boolean quick;
    private final File game = Env.gameDir();
    private volatile String status = "Buscando modSyncer en el servidor…";
    private volatile long done, total;
    /** 0 trabajando, 1 conectar, 2 reiniciar, 3 error, 4 elegir opcionales. */
    private volatile int state;
    private int shownState = -1;
    private volatile List<String> lines = Collections.emptyList();
    private volatile InetSocketAddress sock;
    private volatile Syncer.Plan plan;
    private final Map<Entry, Boolean> choice = new LinkedHashMap<>();

    public SyncScreen(Screen parent, ServerAddress addr, ServerData data, boolean quick) {
        super(Component.literal("modSyncer"));
        this.parent = parent;
        this.addr = addr;
        this.data = data;
        this.quick = quick;
        run(this::check);
    }

    private static void run(Runnable r) {
        Thread t = new Thread(r, "modSyncer");
        t.setDaemon(true);
        t.start();
    }

    public static boolean consumeAllowed(ServerAddress a) {
        return ALLOWED.remove(a.toString());
    }

    private String key() {
        return data != null ? data.ip : addr.toString();
    }

    private void check() {
        try {
            Optional<ResolvedServerAddress> r = ServerNameResolver.DEFAULT.resolveAddress(addr);
            if (!r.isPresent()) {
                state = 1;
                return;
            }
            sock = r.get().asInetSocketAddress();
            List<Entry> list = Syncer.list(sock, 4000);
            status = "Comparando " + list.size() + " archivos con tu instancia…";
            Syncer.Plan p = Syncer.plan(game, list);
            plan = p;
            Set<String> skip = Syncer.skipped(game, key());
            boolean ask = false;
            for (Entry e : p.optional) if (!skip.contains(e.name)) ask = true;
            if (ask) {
                for (Entry e : p.optional) if (choice.size() < MAX_OPTIONAL) choice.put(e, false);
                state = 4;
            } else if (p.required.isEmpty()) {
                state = 1;
            } else {
                download(p.required);
            }
        } catch (Syncer.NotSupported e) {
            state = 1;
        } catch (Exception e) {
            fail(e);
        }
    }

    private void fail(Exception e) {
        ModSyncer.warn("fallo sincronizando con " + addr, e);
        List<String> l = new ArrayList<>();
        l.add("No se pudo sincronizar: " + e.getMessage());
        l.add("Puedes entrar igual (si faltan mods, el servidor te avisará).");
        lines = l;
        state = 3;
    }

    private void download(List<Entry> todo) {
        state = 0;
        try {
            final Syncer.Result res = Syncer.sync(game, sock, todo, (what, d, t) -> {
                status = what;
                done = d;
                total = t;
            });
            if (!res.packs.isEmpty()) {
                final Minecraft mc = Minecraft.getInstance();
                mc.execute(() -> {
                    PackRepository repo = mc.getResourcePackRepository();
                    repo.reload();
                    List<String> sel = new ArrayList<>(repo.getSelectedIds());
                    for (String p : res.packs) if (!sel.contains("file/" + p)) sel.add("file/" + p);
                    repo.setSelected(sel);
                    mc.options.updateResourcePacks(repo);
                });
            }
            if (res.mods.isEmpty()) {
                state = 1;
                return;
            }
            List<String> l = new ArrayList<>();
            l.add("Se instalaron " + res.mods.size() + " mod(s):");
            for (int i = 0; i < Math.min(6, res.mods.size()); i++) l.add("  · " + res.mods.get(i));
            if (res.mods.size() > 6) l.add("  · y " + (res.mods.size() - 6) + " más");
            if (!res.leftovers.isEmpty()) l.add("Las versiones viejas se borran al cerrar Minecraft.");
            l.add("Minecraft tiene que reiniciarse para cargarlos.");
            lines = l;
            state = 2;
        } catch (Exception e) {
            fail(e);
        }
    }

    private void confirmChoice() {
        final List<Entry> todo = new ArrayList<>(plan.required);
        Set<String> declined = new HashSet<>();
        for (Map.Entry<Entry, Boolean> c : choice.entrySet()) {
            if (c.getValue()) todo.add(c.getKey());
            else declined.add(c.getKey().name);
        }
        Syncer.saveSkipped(game, key(), declined);
        status = "Descargando…";
        state = 0;
        if (todo.isEmpty()) {
            state = 1;
            return;
        }
        run(() -> download(todo));
    }

    private void connect() {
        ALLOWED.add(addr.toString());
        ConnectScreen.startConnecting(parent, Minecraft.getInstance(), addr, data, quick, null);
    }

    @Override
    public void tick() {
        if (state == 1) {
            state = -1;
            connect();
        } else if (state != shownState) {
            shownState = state;
            rebuildWidgets();
        }
    }

    @Override
    protected void init() {
        int y = height / 2 + 40;
        if (state == 4) {
            int colW = Math.min(220, width / 2 - 20), x0 = width / 2 - colW;
            int i = 0, top = 64;
            for (final Entry e : choice.keySet()) {
                int cx = x0 + (i % 2) * colW, cy = top + (i / 2) * 22;
                String label = (e.kind.equals("resourcepack") ? "[pack] " : "") + e.name.replace(".jar", "");
                addRenderableWidget(Checkbox.builder(Component.literal(label), font).pos(cx, cy).maxWidth(colW - 8).selected(choice.get(e)).onValueChange((cb, v) -> choice.put(e, v)).build());
                i++;
            }
            int by = Math.min(height - 28, top + ((choice.size() + 1) / 2) * 22 + 14);
            addRenderableWidget(Button.builder(Component.literal("Continuar"), b -> confirmChoice()).bounds(width / 2 - 155, by, 150, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Cancelar"), b -> minecraft.setScreen(parent)).bounds(width / 2 + 5, by, 150, 20).build());
        } else if (state == 2) {
            addRenderableWidget(Button.builder(Component.literal("Reiniciar Minecraft"), b -> {
                Restart.launch(addr.toString());
                minecraft.stop();
            }).bounds(width / 2 - 155, y, 150, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Cerrar Minecraft"), b -> minecraft.stop()).bounds(width / 2 + 5, y, 150, 20).build());
        } else if (state == 3) {
            addRenderableWidget(Button.builder(Component.literal("Entrar igual"), b -> connect()).bounds(width / 2 - 155, y, 150, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Volver"), b -> minecraft.setScreen(parent)).bounds(width / 2 + 5, y, 150, 20).build());
        } else {
            addRenderableWidget(Button.builder(Component.literal("Cancelar"), b -> minecraft.setScreen(parent)).bounds(width / 2 - 75, y, 150, 20).build());
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        if (state == 4) {
            g.drawCenteredString(font, Component.literal("modSyncer · " + (data != null ? data.name : addr.toString())), width / 2, 16, 0x86CF5A);
            int req = plan.required.size();
            g.drawCenteredString(font, Component.literal(req == 0 ? "Tienes todos los mods obligatorios." : req + " mod(s) obligatorio(s) se descargan sí o sí."), width / 2, 30, 0xDDDDDD);
            g.drawCenteredString(font, Component.literal("Opcionales (minimapas, shaders, cosméticos, resourcepacks). Marca los que quieras:"), width / 2, 44, 0x999999);
            return;
        }
        g.drawCenteredString(font, Component.literal("modSyncer"), width / 2, height / 2 - 70, 0x86CF5A);
        if (state == 2 || state == 3) {
            int y = height / 2 - 50;
            for (String l : lines) {
                g.drawCenteredString(font, Component.literal(l), width / 2, y, 0xFFFFFF);
                y += 11;
            }
            return;
        }
        g.drawCenteredString(font, Component.literal(status), width / 2, height / 2 - 30, 0xDDDDDD);
        if (total > 0) {
            int w = 200, x = width / 2 - w / 2, yy = height / 2 - 12;
            g.fill(x, yy, x + w, yy + 6, 0xFF303030);
            g.fill(x, yy, x + (int) (w * Math.min(1.0, done / (double) total)), yy + 6, 0xFF86CF5A);
            g.drawCenteredString(font, Component.literal((done >> 10) + " / " + (total >> 10) + " KB"), width / 2, yy + 10, 0x999999);
        }
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return state != 0;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
