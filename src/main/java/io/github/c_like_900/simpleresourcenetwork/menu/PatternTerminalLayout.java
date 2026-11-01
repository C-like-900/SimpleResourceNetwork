package io.github.c_like_900.simpleresourcenetwork.menu;

/** Shared coordinates of recipe samples, real template slots and player inventory. */
public final class PatternTerminalLayout {
    public static final int WIDTH=328,HEIGHT=236,RECIPE_Y=68,SCROLL_MAX=6;
    public record Position(int x,int y) { public boolean visible(){return x>=0 && y>=0;} }
    private static final Position HIDDEN=new Position(-2000,-2000);
    private PatternTerminalLayout() {}
    public static Position position(int slot,boolean processing,int inputs,int outputs) {
        if(slot>=0 && slot<81) {
            if(!processing) return slot<9?new Position(52+(slot%3)*18,RECIPE_Y+(slot/3)*18):HIDDEN;
            int row=slot/9-Math.clamp(inputs,0,SCROLL_MAX);
            return row>=0 && row<3?new Position(16+(slot%9)*18,RECIPE_Y+row*18):HIDDEN;
        }
        if(slot>=81 && slot<108) {
            if(!processing) return slot==81?new Position(158,86):HIDDEN;
            int index=slot-81,row=index/3-Math.clamp(outputs,0,SCROLL_MAX);
            return row>=0 && row<3?new Position(252+(index%3)*18,RECIPE_Y+row*18):HIDDEN;
        }
        if(slot==108) return new Position(204,154);
        if(slot==109) return new Position(262,154);
        if(slot>=110 && slot<137) return new Position(8+(slot-110)%9*18,145+(slot-110)/9*18);
        if(slot>=137 && slot<146) return new Position(8+(slot-137)*18,205);
        return HIDDEN;
    }
}
