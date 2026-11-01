package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerLayout;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import io.github.c_like_900.simpleresourcenetwork.progression.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import java.util.*;
import static io.github.c_like_900.simpleresourcenetwork.menu.ControllerLayout.*;

/** Subsystem overview, independent level tracks, and a focused server-authoritative purchase page. */
public class ControllerScreen extends AbstractContainerScreen<ControllerMenu> {
    private DevelopmentBranch group=DevelopmentBranch.ENERGY;
    private DevelopmentAttribute selected;
    private int noticeTicks;
    private String lastMessage="";
    private DarkButton buy,back;
    public ControllerScreen(ControllerMenu menu,Inventory inventory,Component title) {super(menu,inventory,title,ControllerLayout.WIDTH,ControllerLayout.HEIGHT);}
    @Override protected void init() {
        super.init();
        addRenderableWidget(DarkButton.builder(Component.literal("Фильтры сети"),b->send(ControllerMenu.FILTERS_BUTTON)).bounds(leftPos+NAV_X,topPos+BUTTON_Y,NAV_WIDTH,BUTTON_HEIGHT).build());
        back=addRenderableWidget(DarkButton.builder(Component.literal("< Ветки"),b->{selected=null;updateButtons();}).bounds(leftPos+CONTENT_X+CONTENT_WIDTH-54,topPos+55,54,16).build());
        buy=addRenderableWidget(DarkButton.builder(Component.empty(),b->{var v=view(selected);if(v!=null)send(selected.ordinal()+ControllerMenu.UPGRADE_STRIDE*v.level());}).bounds(leftPos+CONTENT_X,topPos+BUTTON_Y,CONTENT_WIDTH,BUTTON_HEIGHT).build());
        updateButtons();
    }
    private void send(int button) {if(minecraft!=null && minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,button);}
    private DevelopmentView view(DevelopmentAttribute a) {var s=menu.getSnapshot();return a==null || s==null?null:s.attributes().get(a.ordinal());}
    private List<DevelopmentAttribute> tracks() {return Arrays.stream(DevelopmentAttribute.values()).filter(a->a.branch()==group).toList();}
    private void updateButtons() {
        if(buy==null)return;buy.visible=selected!=null;back.visible=selected!=null;var v=view(selected);
        buy.active=v!=null && v.affordable() && v.level()<v.maximum();
        buy.setMessage(Component.literal(v==null?"Получение данных…":v.level()>=v.maximum()?"Ветка завершена":v.affordable()?"Улучшить до уровня "+(v.level()+1):"Не хватает ресурсов"));
    }
    @Override protected void containerTick() {
        super.containerTick();updateButtons();var s=menu.getSnapshot();
        if(s!=null && !lastMessage.equals(s.message())) {lastMessage=s.message();noticeTicks=lastMessage.isEmpty()?0:100;}else if(noticeTicks>0)noticeTicks--;
    }
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float delta) {
        g.fillGradient(0,0,width,height,0xC0101010,0xD0101010);fill(g,0,0,WIDTH,HEIGHT,0xFF25272E);outline(g,0,0,WIDTH,HEIGHT,0xFF535B67);fill(g,3,3,WIDTH-6,16,0xFF181C23);
        var s=menu.getSnapshot();fill(g,8,45,WIDTH-16,3,0xFF13161C);
        if(s!=null && s.capacity()>0)fill(g,8,45,(int)Math.clamp((long)s.energy()*(WIDTH-16)/s.capacity(),0,WIDTH-16),3,0xFFD4AE64);
        for(var branch:DevelopmentBranch.values()) {
            int y=NAV_Y+branch.ordinal()*NAV_STEP;fill(g,NAV_X,y,NAV_WIDTH,NAV_HEIGHT,branch==group?0xFF344550:0xFF1B2028);
            if(branch==group)fill(g,NAV_X,y,2,NAV_HEIGHT,0xFF82D5DA);
            if(s!=null) {
                int level=0,max=0;for(var a:DevelopmentAttribute.values())if(a.branch()==branch){var v=view(a);level+=v.level();max+=v.maximum();}
                if(max>0 && level>0)fill(g,NAV_X+4,y+NAV_HEIGHT-2,(NAV_WIDTH-8)*level/max,1,0xFF72BDA0);
            }
        }
        fill(g,DETAIL_X,DETAIL_Y,DETAIL_WIDTH,180,0xFF191E26);outline(g,DETAIL_X,DETAIL_Y,DETAIL_WIDTH,180,0xFF414C5B);
        if(s==null)return;
        if(selected==null) {
            var tracks=tracks();for(int i=0;i<tracks.size();i++) {
                var a=tracks.get(i);var v=view(a);int y=trackY(i);boolean hover=inside(mx-leftPos,my-topPos,CONTENT_X,y,CONTENT_WIDTH,TRACK_HEIGHT);
                fill(g,CONTENT_X,y,CONTENT_WIDTH,TRACK_HEIGHT,hover?0xFF2D414C:0xFF222B35);outline(g,CONTENT_X,y,CONTENT_WIDTH,TRACK_HEIGHT,hover?0xFF7BC9D0:0xFF3A4C5A);
                g.text(font,Component.literal(fit(a.label(),CONTENT_WIDTH-53)),leftPos+CONTENT_X+7,topPos+y+5,0xFFE2EAF1,false);
                String counter=v.level()+"/"+v.maximum();g.text(font,Component.literal(counter),leftPos+CONTENT_X+CONTENT_WIDTH-7-font.width(counter),topPos+y+5,0xFFCFBA85,false);
                g.text(font,Component.literal(fit(v.currentEffect(),CONTENT_WIDTH-14)),leftPos+CONTENT_X+7,topPos+y+17,0xFF9BB5C3,false);
                int span=CONTENT_WIDTH-22,steps=Math.max(1,v.maximum());for(int n=0;n<=v.maximum();n++) {
                    int nx=CONTENT_X+9+n*span/steps;if(n<steps)fill(g,nx+4,y+35,span/steps-4,1,0xFF465461);
                    fill(g,nx,y+32,5,5,n<=v.level()?0xFF78D1B0:0xFF465461);
                }
            }
        } else {
            fill(g,CONTENT_X,105,CONTENT_WIDTH,1,0xFF384451);var v=view(selected);
            for(int i=0;i<v.costs().size();i++){var c=v.costs().get(i);int y=costY(i);fill(g,CONTENT_X,y,CONTENT_WIDTH,COST_HEIGHT,0xFF252D38);fill(g,CONTENT_X,y,2,COST_HEIGHT,c.available()>=c.required()?0xFF75CAA4:0xFFD67A78);g.item(c.item(),leftPos+CONTENT_X+4,topPos+y+1);}
        }
    }
    @Override protected void extractLabels(GuiGraphicsExtractor g,int mx,int my) {
        text(g,"Контроллер · ветки развития",8,7,WIDTH-16,0xFFE9C880);var s=menu.getSnapshot();
        if(s==null){text(g,"Получение данных сети…",CONTENT_X,80,CONTENT_WIDTH,0xFFADB8C5);return;}
        text(g,s.status()==2?"Конфликт сети":s.status()==1?"Сеть активна":"Нет энергии",8,25,105,s.status()==1?0xFF8DD9AF:0xFFEB9996);
        text(g,String.format("%,d / %,d FE",s.energy(),s.capacity()),CONTENT_X,24,CONTENT_WIDTH,0xFFDCE4EC);
        text(g,noticeTicks>0?lastMessage:s.nodes()+" устр. · "+s.drain()+" FE/т",CONTENT_X,36,CONTENT_WIDTH,noticeTicks>0?0xFFE6C581:0xFF98A7B7);
        for(var b:DevelopmentBranch.values())text(g,b==DevelopmentBranch.ENERGY?"Энергия":b.label(),NAV_X+7,NAV_Y+b.ordinal()*NAV_STEP+5,NAV_WIDTH-14,b==group?0xFFFFFFFF:0xFFBEC8D3);
        if(selected==null){text(g,group.label()+" · независимые ветки",CONTENT_X,59,CONTENT_WIDTH,0xFFE9C880);text(g,"Выберите характеристику. Остальные не изменятся.",CONTENT_X,219,CONTENT_WIDTH,0xFF94A7B7);return;}
        var v=view(selected);text(g,selected.label(),CONTENT_X,60,CONTENT_WIDTH-61,0xFFE9C880);
        text(g,"Сейчас",CONTENT_X,79,46,0xFF91A3B5);text(g,v.currentEffect(),CONTENT_X+50,79,CONTENT_WIDTH-50,0xFFCCD9E5);
        text(g,"После",CONTENT_X,94,46,0xFF91A3B5);text(g,v.nextEffect(),CONTENT_X+50,94,CONTENT_WIDTH-50,0xFF91DFBF);
        if(v.level()>=v.maximum()){text(g,"Все уровни этой ветки приобретены.",CONTENT_X,126,CONTENT_WIDTH,0xFF91DFBF);return;}
        text(g,"Стоимость · уровень "+(v.level()+1),CONTENT_X,111,CONTENT_WIDTH-100,0xFF96A9BA);right(g,"Есть / нужно",CONTENT_X+CONTENT_WIDTH,111,98,0xFF96A9BA);
        for(int i=0;i<v.costs().size();i++){var c=v.costs().get(i);int y=costY(i)+5;text(g,c.item().getHoverName().getString(),CONTENT_X+24,y,CONTENT_WIDTH-109,0xFFE0E6ED);right(g,compact(c.available())+" / "+compact(c.required()),CONTENT_X+CONTENT_WIDTH-5,y,77,c.available()>=c.required()?0xFF91DFBF:0xFFED9290);}
        if(v.costs().size()<4)text(g,"Оплата из сети один раз. Другие ветки независимы.",CONTENT_X,Math.max(181,costY(v.costs().size())+5),CONTENT_WIDTH,0xFF8FA0B2);
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice) {
        int x=(int)e.x()-leftPos,y=(int)e.y()-topPos;
        if(e.button()==0 && inside(x,y,NAV_X,NAV_Y,NAV_WIDTH,DevelopmentBranch.COUNT*NAV_STEP)) {
            int index=(y-NAV_Y)/NAV_STEP;if((y-NAV_Y)%NAV_STEP<NAV_HEIGHT){group=DevelopmentBranch.values()[index];selected=null;updateButtons();}return true;
        }
        if(e.button()==0 && selected==null && menu.getSnapshot()!=null){var list=tracks();for(int i=0;i<list.size();i++)if(inside(x,y,CONTENT_X,trackY(i),CONTENT_WIDTH,TRACK_HEIGHT)){selected=list.get(i);updateButtons();return true;}}
        return super.mouseClicked(e,twice);
    }
    @Override public boolean keyPressed(KeyEvent e){if(e.key()==256 && selected!=null){selected=null;updateButtons();return true;}return super.keyPressed(e);}
    @Override protected void extractTooltip(GuiGraphicsExtractor g,int mx,int my) {
        int x=mx-leftPos,y=my-topPos;List<Component> lines=new ArrayList<>();var s=menu.getSnapshot();if(s==null)return;
        if(inside(x,y,NAV_X,NAV_Y,NAV_WIDTH,DevelopmentBranch.COUNT*NAV_STEP)) {
            var branch=DevelopmentBranch.values()[(y-NAV_Y)/NAV_STEP];lines.add(Component.literal(branch.label()));
            for(var a:DevelopmentAttribute.values())if(a.branch()==branch){var v=view(a);lines.add(Component.literal(a.label()+": "+v.level()+"/"+v.maximum()+" · "+v.currentEffect()));}
        } else if(selected==null) {
            var list=tracks();for(int i=0;i<list.size();i++)if(inside(x,y,CONTENT_X,trackY(i),CONTENT_WIDTH,TRACK_HEIGHT)){var a=list.get(i);var v=view(a);lines.add(Component.literal(a.label()+" · "+v.level()+"/"+v.maximum()));lines.add(Component.literal(a.description()));lines.add(Component.literal("Сейчас: "+v.currentEffect()));lines.add(Component.literal("Следующий уровень: "+v.nextEffect()));lines.add(Component.literal("Можно развивать любые ветки в любом порядке."));}
        } else {
            var v=view(selected);
            if(inside(x,y,CONTENT_X,COST_Y,CONTENT_WIDTH,4*COST_STEP)){int i=(y-COST_Y)/COST_STEP;if(i<v.costs().size()){var c=v.costs().get(i);lines.add(c.item().getHoverName());lines.add(Component.literal(String.format("В сети: %,d · нужно: %,d",c.available(),c.required())));}}
            else if(inside(x,y,CONTENT_X,55,CONTENT_WIDTH-56,17)){lines.add(Component.literal(selected.label()));lines.add(Component.literal(selected.description()));lines.add(Component.literal("Уровень: "+v.level()+" / "+v.maximum()));}
            else if(inside(x,y,CONTENT_X,77,CONTENT_WIDTH,12))lines.add(Component.literal(v.currentEffect()));
            else if(inside(x,y,CONTENT_X,92,CONTENT_WIDTH,12))lines.add(Component.literal(v.nextEffect()));
            else if(inside(x,y,CONTENT_X,BUTTON_Y,CONTENT_WIDTH,BUTTON_HEIGHT)){lines.add(Component.literal(v.availability()));lines.add(Component.literal("Сервер проверит и спишет всю стоимость одной операцией. Остальные характеристики не изменятся."));}
        }
        if(inside(x,y,8,21,WIDTH-16,23)){lines.add(Component.literal(String.format("Энергия: %,d / %,d FE · расход: %,d FE/т",s.energy(),s.capacity(),s.drain())));if(noticeTicks>0)lines.add(Component.literal(lastMessage));}
        if(lines.isEmpty())super.extractTooltip(g,mx,my);else g.setTooltipForNextFrame(font,lines.stream().flatMap(line->font.split(line,Math.max(80,Math.min(300,width-24))).stream()).toList(),mx,my);
    }
    private void fill(GuiGraphicsExtractor g,int x,int y,int w,int h,int color){if(w>0 && h>0)g.fill(leftPos+x,topPos+y,leftPos+x+w,topPos+y+h,color);}
    private void outline(GuiGraphicsExtractor g,int x,int y,int w,int h,int color){g.outline(leftPos+x,topPos+y,w,h,color);}
    private String fit(String value,int max){return font.width(value)<=max?value:font.plainSubstrByWidth(value,Math.max(0,max-font.width("…")))+"…";}
    private void text(GuiGraphicsExtractor g,String value,int x,int y,int max,int color){g.text(font,Component.literal(fit(value,max)),x,y,color,false);}
    private void right(GuiGraphicsExtractor g,String value,int end,int y,int max,int color){String fitted=fit(value,max);g.text(font,Component.literal(fitted),end-font.width(fitted),y,color,false);}
    private static String compact(int n){return n>=1_000_000?String.format(Locale.ROOT,"%.1fМ",n/1_000_000d).replace(".0",""):n>=1000?String.format(Locale.ROOT,"%.1fк",n/1000d).replace(".0",""):Integer.toString(n);}
    private static boolean inside(int x,int y,int bx,int by,int w,int h){return x>=bx && x<bx+w && y>=by && y<by+h;}
}
