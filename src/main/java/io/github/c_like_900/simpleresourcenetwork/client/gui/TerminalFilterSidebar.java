package io.github.c_like_900.simpleresourcenetwork.client.gui;

import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilter;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilterState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.Locale;

/** Compact left category selector; selection and search belong only to its menu. */
public final class TerminalFilterSidebar {
    private final TerminalFilterState state;
    private final Font font;
    private final int x, y, width, maxHeight;
    private final Runnable changed;
    private final EditBox search;
    private int offset;

    public TerminalFilterSidebar(TerminalFilterState state, Font font, int x, int y, int width, int height,
                                 boolean withSearch, Runnable changed) {
        this.state=state; this.font=font; this.x=x; this.y=y; this.width=width; this.maxHeight=height; this.changed=changed;
        this.search=withSearch ? new EditBox(font,x+5,y+TerminalFilterPanelLayout.measure(state.filters().size(),height,true).searchY(),width-10,14,
                Component.translatable("gui.simple_resource_network.filters.search")) : null;
        if(search!=null) {
            search.setMaxLength(64);
            search.setHint(Component.translatable("gui.simple_resource_network.filters.search"));
            search.setResponder(value -> changed.run());
            search.visible=state.revision()>=0;
        }
    }
    private TerminalFilterPanelLayout layout() {
        return TerminalFilterPanelLayout.measure(state.filters().size(),maxHeight,search!=null);
    }
    public EditBox searchBox() { return search; }
    private String allLabel() { return Component.translatable("gui.simple_resource_network.filters.all").getString(); }
    public boolean matches(ItemStack stack) {
        if(!state.matches(stack)) return false;
        String query=search==null ? "" : search.getValue().strip().toLowerCase(Locale.ROOT);
        return query.isEmpty() || stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(query)
                || BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().contains(query);
    }
    public void draw(GuiGraphicsExtractor graphics,int mouseX,int mouseY) {
        boolean loaded=state.revision()>=0;
        TerminalFilterPanelLayout layout=layout();
        int panelHeight=loaded ? layout.height() : 42;
        if(search!=null) { search.visible=loaded; search.setY(y+layout.searchY()); }
        graphics.fill(x,y,x+width,y+panelHeight,0xFF202026);
        graphics.outline(x,y,width,panelHeight,0xFF454550);
        text(graphics,"Фильтры",x+5,y+5,width-10,0xFFFFBB55);
        if(!loaded) { text(graphics,"Загрузка…",x+5,y+23,width-10,0xFF888899); return; }
        var filters=state.filters();
        int total=filters.size()+1, rows=layout.rows();
        offset=Math.clamp(offset,0,Math.max(0,total-rows));
        for(int row=0;row<rows;row++) {
            int index=offset+row;
            TerminalFilter filter=index==0 ? null : filters.get(index-1);
            String id=filter==null ? "" : filter.id();
            String name=filter==null ? allLabel() : filter.name();
            int rowY=y+19+row*18;
            boolean selected=state.selectedId().equals(id);
            boolean hover=contains(mouseX,mouseY,x+3,rowY,width-6,18);
            graphics.fill(x+3,rowY,x+width-3,rowY+17,selected ? 0xFF344654 : hover ? 0xFF2A2A32 : 0xFF18181D);
            if(selected) graphics.outline(x+3,rowY,width-6,17,0xFF66CCD9);
            graphics.item(filter==null ? new ItemStack(Items.COMPASS) : filter.iconStack(),x+4,rowY);
            text(graphics,filter==null ? "Все" : name,x+22,rowY+4,width-27,selected ? 0xFFFFFFFF : 0xFFBBBBCC);
            if(hover) tooltip(graphics,Component.literal(name+"\n").append(
                    Component.translatable("gui.simple_resource_network.filters.display_only")),mouseX,mouseY);
        }
        if(layout.paged()) {
            int pageY=y+layout.activeY()-14;
            text(graphics,"<",x+7,pageY,12,0xFFDDDDDD);
            text(graphics,(offset+1)+"–"+(offset+rows)+" / "+total,x+22,pageY,width-43,0xFF888899);
            text(graphics,">",x+width-13,pageY,10,0xFFDDDDDD);
        }
        TerminalFilter active=state.selected();
        String name=active==null ? allLabel() : active.name();
        text(graphics,name,x+5,y+layout.activeY(),width-10,0xFF66DDEE);
        if(contains(mouseX,mouseY,x+3,y+layout.activeY()-1,width-6,12))
            tooltip(graphics,Component.literal("Активный фильтр: "+name),mouseX,mouseY);
    }
    public boolean mouseClicked(MouseButtonEvent event) {
        TerminalFilterPanelLayout layout=layout();
        if(event.button()!=0 || !contains(event.x(),event.y(),x,y,width,state.revision()<0 ? 42 : layout.height())) return false;
        if(state.revision()<0) return true;
        int row=(int)(event.y()-y-19)/18;
        if(event.y()>=y+19 && row>=0 && row<layout.rows()) {
            int index=offset+row;
            if(index<=state.filters().size()) { state.select(index==0 ? "" : state.filters().get(index-1).id()); changed.run(); }
            return true;
        }
        int pageY=y+layout.activeY()-14;
        if(layout.paged() && event.y()>=pageY-2 && event.y()<pageY+11) {
            if(event.x()<x+width/2.0) offset=Math.max(0,offset-layout.rows());
            else offset=Math.min(Math.max(0,state.filters().size()+1-layout.rows()),offset+layout.rows());
            return true;
        }
        return false;
    }
    public boolean mouseScrolled(double mouseX,double mouseY,double scrollY) {
        var layout=layout();
        if(!contains(mouseX,mouseY,x,y,width,layout.height())) return false;
        offset=Math.clamp(offset+(scrollY<0 ? 1 : -1),0,Math.max(0,state.filters().size()+1-layout.rows()));
        return true;
    }
    public boolean keyPressed(KeyEvent event) {
        if(search==null || !search.isFocused()) return false;
        if(event.key()==256) search.setFocused(false); else search.keyPressed(event);
        return true;
    }
    public boolean charTyped(CharacterEvent event) { return search!=null && search.isFocused() && search.charTyped(event); }
    private void text(GuiGraphicsExtractor graphics,String value,int tx,int ty,int limit,int color) {
        if(font.width(value)>limit) value=font.plainSubstrByWidth(value,Math.max(0,limit-font.width("…")))+"…";
        graphics.text(font,Component.literal(value),tx,ty,color,false);
    }
    private void tooltip(GuiGraphicsExtractor graphics,Component value,int mouseX,int mouseY) {
        graphics.setTooltipForNextFrame(font,font.split(value,210),mouseX,mouseY);
    }
    private static boolean contains(double px,double py,int x,int y,int w,int h) {
        return px>=x && px<x+w && py>=y && py<y+h;
    }
}
