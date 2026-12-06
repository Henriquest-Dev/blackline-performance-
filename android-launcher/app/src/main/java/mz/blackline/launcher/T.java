package mz.blackline.launcher;

/** Theme palette. Noir (preto e branco), Rosso (vermelho e preto), Blanc (vermelho e branco). */
final class T {
    static final int RED = 0xFFE11D2A;
    static final int INK = 0xFF0B0B0C;

    final String id;
    int bg, card, card2, line, tx, tx2, tx3, ac, acTx, careBg, careTx, map, mapBlock, mapRoad, mapRoad2;
    boolean light;

    private T(String id) { this.id = id; }

    static T get(String id) {
        T t = new T(id);
        if ("blanc".equals(id)) {
            t.light = true;
            t.bg = 0xFFF2F2F0; t.card = 0xFFFFFFFF; t.card2 = 0xFFF1F1EE; t.line = 0x14000000;
            t.tx = INK; t.tx2 = 0x8C0B0B0C; t.tx3 = 0x5C0B0B0C;
            t.ac = RED; t.acTx = 0xFFFFFFFF; t.careBg = RED; t.careTx = 0xFFFFFFFF;
            t.map = 0xFFE9E9E5; t.mapBlock = 0xFFE0E0DB; t.mapRoad = 0xFFFFFFFF; t.mapRoad2 = 0xFFF7F7F4;
        } else {
            t.bg = INK; t.card = 0xFF171719; t.card2 = 0xFF222225; t.line = 0x17FFFFFF;
            t.tx = 0xFFFFFFFF; t.tx2 = 0x8CFFFFFF; t.tx3 = 0x52FFFFFF;
            t.map = 0xFF141416; t.mapBlock = 0xFF19191C; t.mapRoad = 0xFF2A2A2E; t.mapRoad2 = 0xFF222226;
            if ("rosso".equals(id)) {
                t.ac = RED; t.acTx = 0xFFFFFFFF; t.careBg = RED; t.careTx = 0xFFFFFFFF;
            } else {
                t.ac = 0xFFFFFFFF; t.acTx = INK; t.careBg = 0xFFFFFFFF; t.careTx = INK;
            }
        }
        return t;
    }
}
