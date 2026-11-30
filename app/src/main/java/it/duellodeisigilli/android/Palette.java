package it.duellodeisigilli.android;

final class Palette {
    static final int BACKGROUND = 0xff101017;
    static final int PANEL = 0xff1c1925;
    static final int EDGE = 0xff40384d;
    static final int TEXT = 0xfff8f0e7;
    static final int MUTED = 0xffbcb2c5;
    static final int AMBER = 0xfff3c885;
    static final int JADE = 0xff8cddcc;
    static final int ERROR = 0xffffa7b5;

    static int color(int player) {
        return player == 0 ? AMBER : JADE;
    }

    private Palette() {}
}
