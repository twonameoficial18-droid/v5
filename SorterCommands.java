package com.example.sorter;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

import java.util.*;

/**
 * Lógica única dos comandos. É chamada por dois caminhos:
 * Chamada pelo comando nativo "#sorter ..." registrado no Baritone (ver BaritoneCommandBridge).
 * Nada aqui é enviado ao servidor.
 */
public final class SorterCommands {
    private SorterCommands() {}

    public static final List<String> NAMES = List.of("start", "stop", "scan", "radius", "status", "category",
            "categories", "collect", "get", "find", "plan", "report", "return", "chests", "pause", "resume", "delay", "trapped", "barrels", "shulkers", "whitelist", "keep", "custom", "assign", "protect", "unprotect", "pull", "gui", "help");

    public static void run(List<String> a) {
        SorterConfig cfg = SorterConfig.get();
        String cmd = a.isEmpty() ? "help" : a.get(0).toLowerCase(Locale.ROOT);
        switch (cmd) {
            case "start" -> SorterMod.start(SortTask.Mode.ORGANIZE, null);
            case "stop" -> SorterMod.stopTask("Interrompido pelo jogador.");
            case "scan" -> SorterMod.start(SortTask.Mode.SCAN, null);
            case "collect", "juntar" -> {
                if (a.size() < 2) { SorterMod.say("Uso: #sorter collect <categoria>  (ex.: #sorter collect wood)"); return; }
                String id = a.get(1).toLowerCase(Locale.ROOT);
                if (id.equals("hand") || id.equals("mao") || id.equals("mão")) {
                    ItemStack h = heldStack();
                    if (h == null) { SorterMod.say("Segure um item na mão."); return; }
                    id = ItemClassifier.classify(h);
                    SorterMod.say("Categoria do item da mão: " + Category.labelOf(id));
                }
                if (Category.byId(id) == null && !cfg.customCategories.containsKey(id)) {
                    SorterMod.say("Categoria desconhecida: " + id + ". Veja '#sorter categories'."); return;
                }
                SorterMod.startCollect(id);
            }
            case "status" -> SorterMod.statusLines().forEach(SorterMod::say);
            case "pause" -> { if (SorterMod.task != null && SorterMod.task.isRunning()) SorterMod.task.pause(); else SorterMod.say("Nada em execução."); }
            case "resume" -> { if (SorterMod.task != null && SorterMod.task.isRunning()) SorterMod.task.resume(); else SorterMod.say("Nada em execução."); }
            case "get", "pegar" -> {
                String itemArg = null;
                int qty = 0;                                              // 0 = tudo
                for (int i = 1; i < a.size(); i++) {
                    if (a.get(i).matches("\\d+")) qty = Integer.parseInt(a.get(i)); else itemArg = a.get(i);
                }
                String id = parseItem(itemArg);                           // sem item = o da mão
                if (id == null) { SorterMod.say("Segure um item na mão, ou diga o nome: #sorter get minecraft:diamond 64"); return; }
                SorterMod.startGet(id, qty);
            }
            case "find", "achar" -> find(a);
            case "plan", "plano" -> plan();
            case "report", "relatorio" -> {
                if (SorterMod.lastReport.isEmpty()) SorterMod.say("Nenhum relatório ainda. Ele é gerado ao fim de cada execução.");
                else SorterMod.lastReport.forEach(SorterMod::say);
            }
            case "return" -> {
                if (a.size() > 1) { cfg.returnToStart = a.get(1).equalsIgnoreCase("on"); cfg.save(); }
                SorterMod.say("Voltar ao ponto de partida ao terminar: " + (cfg.returnToStart ? "ligado" : "desligado"));
            }
            case "chests", "baus" -> listChests();
            case "delay" -> {
                try {
                    int d = Integer.parseInt(a.get(1));
                    if (d < 1 || d > 20) throw new NumberFormatException();
                    cfg.clickDelayTicks = d; cfg.save();
                    SorterMod.say("Intervalo entre cliques: " + d + " ticks (maior = mais seguro em servidores).");
                } catch (Exception e) { SorterMod.say("Uso: #sorter delay <1-20>   (atual: " + cfg.clickDelayTicks + ")"); }
            }
            case "trapped" -> {
                if (a.size() > 1) { cfg.includeTrappedChests = a.get(1).equalsIgnoreCase("on"); cfg.save(); }
                SorterMod.say("Baús trapped (com redstone): " + (cfg.includeTrappedChests ? "incluídos" : "ignorados"));
            }
            case "shulkers" -> {
                if (a.size() > 1) { cfg.includeShulkers = a.get(1).equalsIgnoreCase("on"); cfg.save(); }
                SorterMod.say("Shulker boxes no chão: " + (cfg.includeShulkers ? "incluídas" : "ignoradas"));
            }
            case "barrels" -> {
                if (a.size() > 1) { cfg.includeBarrels = a.get(1).equalsIgnoreCase("on"); cfg.save(); }
                SorterMod.say("Barris: " + (cfg.includeBarrels ? "incluídos" : "ignorados"));
            }
            case "gui" -> SorterMod.pendingGui = true; // aberto no próximo tick, depois que o chat fechar
            case "radius" -> {
                try {
                    int r = Integer.parseInt(a.get(1));
                    if (r < 1 || r > 64) throw new NumberFormatException();
                    cfg.radius = r; cfg.save();
                    SorterMod.say("Raio definido para " + r + ".");
                } catch (Exception e) { SorterMod.say("Uso: #sorter radius <1-64>"); }
            }
            case "category" -> {
                if (a.size() < 2) { SorterMod.say("Uso: #sorter category <id>. Veja '#sorter categories'."); return; }
                String id = a.get(1).toLowerCase(Locale.ROOT);
                if (Category.byId(id) == null && !cfg.customCategories.containsKey(id)) {
                    SorterMod.say("Categoria desconhecida: " + id); return;
                }
                SorterMod.start(SortTask.Mode.ORGANIZE, id);
            }
            case "categories" -> {
                for (Category c : Category.values()) SorterMod.say(c.id + " - " + c.label);
                cfg.customCategories.forEach((k, v) -> SorterMod.say(k + " - personalizada (" + v.size() + " itens)"));
            }
            case "whitelist" -> editList(cfg.whitelist, a, "whitelist");
            case "keep" -> editList(cfg.keep, a, "keep");
            case "custom" -> custom(a);
            case "assign" -> assign(a);
            case "protect", "unprotect" -> protect(cmd.equals("protect"));
            case "pull" -> {
                if (a.size() < 2) { SorterMod.say("pull = " + (cfg.pullMisplaced ? "on" : "off")); return; }
                cfg.pullMisplaced = a.get(1).equalsIgnoreCase("on"); cfg.save();
                SorterMod.say("Realocar itens fora de lugar: " + (cfg.pullMisplaced ? "ligado" : "desligado"));
            }
            default -> {
                SorterMod.say("Comandos: " + String.join(", ", NAMES));
                SorterMod.say("Exemplos: #sorter get minecraft:diamond | #sorter find minecraft:diamond | #sorter chests | #sorter start | #sorter assign wood + #sorter collect wood | #sorter radius 30 | #sorter category blocks | "
                        + "#sorter whitelist add minecraft:diamond");
            }
        }
    }

    /** Prévia: diz o que seria feito, sem mover nada (usa o conteúdo lido no último scan). */
    private static void plan() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        SorterConfig cfg = SorterConfig.get();
        List<ChestInfo> cs = SorterMod.task != null ? SorterMod.task.chests : SorterMod.lastChests;
        if (cs.stream().noneMatch(c -> c.scanned)) { SorterMod.say("Nenhum baú lido ainda. Rode '#sorter scan' primeiro."); return; }

        Map<String, Integer> count = new LinkedHashMap<>();
        var inv = mc.player.getInventory();
        for (int i = 9; i < 36; i++) {                       // inventário principal (hotbar não é tocada)
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) continue;
            String id = ItemClassifier.idOf(s);
            if (cfg.keep.contains(id) || (!cfg.whitelist.isEmpty() && !cfg.whitelist.contains(id))) continue;
            count.merge(ItemClassifier.classify(s), s.getCount(), Integer::sum);
        }
        net.minecraft.world.phys.Vec3 me = mc.player.position();
        List<ChestInfo> byDist = cs.stream().filter(c -> c.scanned && !c.inaccessible)
                .sorted(Comparator.comparingDouble(c -> net.minecraft.world.phys.Vec3.atCenterOf(c.pos).distanceToSqr(me))).toList();

        SorterMod.say("PRÉVIA (nada será movido):");
        if (count.isEmpty()) SorterMod.say("  Seu inventário principal não tem nada para guardar.");
        Set<ChestInfo> usedEmpty = new HashSet<>();
        for (var e : count.entrySet()) {
            String cat = e.getKey();
            ChestInfo to = byDist.stream().filter(c -> cat.equals(c.category) && !c.noSpace()).findFirst().orElse(null);
            String dest;
            if (to != null) dest = "baú em " + to.pos.toShortString();
            else {
                ChestInfo empty = byDist.stream().filter(c -> c.category == null && c.contents.isEmpty() && !usedEmpty.contains(c)).findFirst().orElse(null);
                if (empty != null) { usedEmpty.add(empty); dest = "baú vazio em " + empty.pos.toShortString() + " (passa a ser de " + Category.labelOf(cat) + ")"; }
                else dest = "SEM BAÚ DISPONÍVEL";
            }
            SorterMod.say("  " + e.getValue() + "x " + Category.labelOf(cat) + " -> " + dest);
        }
        if (cfg.pullMisplaced)
            for (ChestInfo c : byDist)
                if (c.misplaced > 0 && !c.protectedChest && c.category != null)
                    SorterMod.say("  " + c.misplaced + " pilhas fora de lugar em " + c.pos.toShortString() + " (seriam realocadas)");
        SorterMod.say("Para executar: #sorter start");
    }

    /** Onde está um item (usa o conteúdo lido no último scan/organização). */
    private static void find(List<String> a) {
        String id = parseItem(a.size() > 1 ? a.get(1) : null);   // sem argumento = item da mão
        if (id == null) { SorterMod.say("Segure um item na mão, ou diga o nome: #sorter find minecraft:diamond"); return; }
        List<ChestInfo> cs = SorterMod.task != null ? SorterMod.task.chests : SorterMod.lastChests;
        if (cs.stream().noneMatch(c -> c.scanned)) { SorterMod.say("Nenhum baú lido ainda. Rode '#sorter scan' primeiro."); return; }
        List<ChestInfo> hit = cs.stream().filter(c -> c.contents.getOrDefault(id, 0) > 0)
                .sorted((x, y) -> y.contents.get(id) - x.contents.get(id)).toList();
        List<ChestInfo> inside = cs.stream().filter(c -> c.insideShulkers.getOrDefault(id, 0) > 0).toList();
        if (hit.isEmpty() && inside.isEmpty()) { SorterMod.say(id + " não encontrado nos baús lidos."); return; }
        if (!hit.isEmpty()) {
            int total = hit.stream().mapToInt(c -> c.contents.get(id)).sum();
            SorterMod.say(id + ": " + total + " no total, em " + hit.size() + " baús.");
            for (ChestInfo c : hit.stream().limit(8).toList())
                SorterMod.say("  " + c.contents.get(id) + "x em " + c.pos.toShortString() + (c.shulker ? " (shulker)" : ""));
            if (hit.size() > 8) SorterMod.say("  ... e mais " + (hit.size() - 8) + " baús.");
        }
        if (!inside.isEmpty()) {
            int tin = inside.stream().mapToInt(c -> c.insideShulkers.get(id)).sum();
            SorterMod.say(tin + " dentro de shulker boxes guardadas em " + inside.size()
                    + " baús (para pegar, coloque a shulker no chão: o mod abre shulkers colocadas):");
            for (ChestInfo c : inside.stream().limit(5).toList())
                SorterMod.say("  " + c.insideShulkers.get(id) + "x em shulker(s) no baú " + c.pos.toShortString());
        }
    }

    /** Lista os baús conhecidos: posição, categoria, espaço e avisos. */
    private static void listChests() {
        List<ChestInfo> cs = SorterMod.task != null ? SorterMod.task.chests : SorterMod.lastChests;
        if (cs.isEmpty()) { SorterMod.say("Nenhum baú conhecido. Rode '#sorter scan'."); return; }
        SorterMod.say(cs.size() + " baús:");
        for (ChestInfo c : cs.stream().limit(15).toList()) {
            String flags = (c.shulker ? " shulker" : "") + (c.large ? " grande" : "") + (c.protectedChest ? " PROTEGIDO" : "")
                    + (c.inaccessible ? " INACESSÍVEL" : "") + (c.noSpace() ? " SEM ESPAÇO" : "");
            SorterMod.say("  " + c.pos.toShortString() + " - "
                    + (c.category == null ? "sem categoria" : Category.labelOf(c.category))
                    + (c.scanned ? ", " + c.freeSlots + " slots livres" : ", não lido") + flags);
        }
        if (cs.size() > 15) SorterMod.say("  ... e mais " + (cs.size() - 15) + ".");
    }

    /** Item que o jogador segura na mão principal (vazio = null). */
    private static ItemStack heldStack() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return null;
        ItemStack s = mc.player.getMainHandItem();
        return s.isEmpty() ? null : s;
    }

    /** Aceita nome do item ou "hand"/"mao" (e também vazio) = item da mão. */
    private static String parseItem(String raw) {
        if (raw == null || raw.equalsIgnoreCase("hand") || raw.equalsIgnoreCase("mao") || raw.equalsIgnoreCase("mão")) {
            ItemStack h = heldStack();
            return h == null ? null : ItemClassifier.idOf(h);
        }
        String id = raw.contains(":") ? raw : "minecraft:" + raw;
        return BuiltInRegistries.ITEM.keySet().stream().anyMatch(k -> k.toString().equals(id)) ? id : null;
    }

    /** add | remove | list | clear para whitelist e keep. */
    private static void editList(Set<String> set, List<String> a, String name) {
        String op = a.size() > 1 ? a.get(1).toLowerCase(Locale.ROOT) : "list";
        switch (op) {
            case "add", "remove" -> {
                String id = parseItem(a.size() > 2 ? a.get(2) : null);   // sem item = o da mão
                if (id == null) { SorterMod.say("Item inexistente ou mão vazia. Uso: #sorter " + name + " " + op + " <item|hand>"); return; }
                if (op.equals("add")) set.add(id); else set.remove(id);
                SorterConfig.get().save();
                SorterMod.say(id + (op.equals("add") ? " adicionado à " : " removido da ") + name + ".");
            }
            case "clear" -> { set.clear(); SorterConfig.get().save(); SorterMod.say(name + " limpa."); }
            default -> SorterMod.say(name + " (" + set.size() + "): " + (set.isEmpty() ? "vazia" : String.join(", ", set)));
        }
    }

    /** custom create|add|remove|delete|list <nome> [item]. */
    private static void custom(List<String> a) {
        SorterConfig cfg = SorterConfig.get();
        String op = a.size() > 1 ? a.get(1).toLowerCase(Locale.ROOT) : "list";
        if (op.equals("list")) {
            cfg.customCategories.forEach((k, v) -> SorterMod.say(k + ": " + String.join(", ", v)));
            return;
        }
        if (a.size() < 3) { SorterMod.say("Uso: #sorter custom <create|delete|add|remove|list> <nome> [item]"); return; }
        String name = a.get(2).toLowerCase(Locale.ROOT);
        if (Category.byId(name) != null) { SorterMod.say("Nome reservado por categoria embutida."); return; }
        switch (op) {
            case "create" -> cfg.customCategories.computeIfAbsent(name, k -> new LinkedHashSet<>());
            case "delete" -> cfg.customCategories.remove(name);
            case "add", "remove" -> {
                Set<String> items = cfg.customCategories.get(name);
                String id = parseItem(a.size() > 3 ? a.get(3) : null);
                if (items == null || id == null) { SorterMod.say("Categoria ou item inválido."); return; }
                if (op.equals("add")) items.add(id); else items.remove(id);
            }
            default -> { SorterMod.say("Operação desconhecida: " + op); return; }
        }
        cfg.save();
        SorterMod.say("Categoria personalizada '" + name + "' atualizada.");
    }

    private static String targetedChestKey() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.hitResult instanceof BlockHitResult hit)) return null;
        BlockPos pos = ChestScanner.canonical(mc.level, hit.getBlockPos());
        if (pos == null) return null;
        return SorterConfig.key(ChestScanner.dimensionOf(mc.level), pos);
    }

    /** assign <categoria|none>: fixa a categoria do baú que o jogador está olhando. */
    private static void assign(List<String> a) {
        SorterConfig cfg = SorterConfig.get();
        String key = targetedChestKey();
        if (key == null) { SorterMod.say("Olhe para um baú."); return; }
        if (a.size() < 2) { SorterMod.say("Uso: #sorter assign <categoria|none>"); return; }
        String id = a.get(1).toLowerCase(Locale.ROOT);
        if (id.equals("hand") || id.equals("mao") || id.equals("mão")) {
            ItemStack h = heldStack();
            if (h == null) { SorterMod.say("Segure um item na mão."); return; }
            id = ItemClassifier.classify(h);
        }
        if (id.equals("none")) cfg.chestAssignments.remove(key);
        else if (Category.byId(id) != null || cfg.customCategories.containsKey(id)) cfg.chestAssignments.put(key, id);
        else { SorterMod.say("Categoria desconhecida: " + id); return; }
        cfg.save();
        SorterMod.say("Baú atribuído a: " + id);
    }

    private static void protect(boolean on) {
        SorterConfig cfg = SorterConfig.get();
        String key = targetedChestKey();
        if (key == null) { SorterMod.say("Olhe para um baú."); return; }
        if (on) cfg.protectedChests.add(key); else cfg.protectedChests.remove(key);
        cfg.save();
        SorterMod.say(on ? "Baú protegido: nenhum item será retirado dele." : "Proteção removida.");
    }
}
