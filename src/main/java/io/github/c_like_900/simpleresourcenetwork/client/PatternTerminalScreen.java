package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.menu.*;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import java.util.*;

/** Recipe above, player inventory below, physical template operation in a separate card. */
public class PatternTerminalScreen extends AbstractContainerScreen<PatternTerminalMenu> {
    private int inputRow,outputRow;
    private boolean lastMode,dragInputs,dragOutputs;
    private DarkButton craft,process,encode;
    public PatternTerminalScreen(PatternTerminalMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title,PatternTerminalLayout.WIDTH,PatternTerminalLayout.HEIGHT);
    }
    @Override protected void init() {
        super.init();
        if(menu.isWireless()) io.github.c_like_900.simpleresourcenetwork.client.gui.WirelessTerminalTabs.add(
                b->addRenderableWidget(b),menu.containerId,leftPos+imageWidth+2,topPos+4,1);
        craft=button("Верстак 3×3",8,26,126,()->{if(menu.isProcessingMode()) send(2);});
        process=button("Обработка",140,26,126,()->{if(!menu.isProcessingMode()) send(2);});
        button("Сброс",274,26,46,()->send(1)).setTooltip(Tooltip.create(Component.literal("Очистить образцы рецепта. Предметы в инвентаре не расходуются.")));
        encode=button("Записать шаблон",194,190,118,()->send(0));
        encode.setTooltip(Tooltip.create(Component.literal("Записать рецепт в одну карточку. Ингредиенты в верхних слотах служат образцами и не расходуются.")));
        syncLayout();
    }
    private DarkButton button(String value,int x,int y,int w,Runnable action) {
        return addRenderableWidget(DarkButton.builder(Component.literal(value),b->action.run())
                .bounds(leftPos+x,topPos+y,w,18).build());
    }
    private void send(int id) {
        if(minecraft!=null && minecraft.gameMode!=null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
    }
    private void syncLayout() {
        boolean mode=menu.isProcessingMode();
        if(lastMode!=mode) { inputRow=0;outputRow=0;dragInputs=false;dragOutputs=false;lastMode=mode; }
        for(int i=0;i<menu.slots.size();i++) {
            var p=PatternTerminalLayout.position(i,mode,inputRow,outputRow);
            SlotPositioner.setSlotPosition(menu.slots.get(i),p.x(),p.y());
        }
        if(craft!=null) {craft.active=mode;process.active=!mode;encode.active=canWrite();}
    }
    private boolean hasInput() {
        for(int i=0;i<(menu.isProcessingMode()?81:9);i++) if(menu.slots.get(i).hasItem()) return true;
        return false;
    }
    private boolean hasResult() {
        for(int i=81;i<(menu.isProcessingMode()?108:82);i++) if(menu.slots.get(i).hasItem()) return true;
        return false;
    }
    private boolean canWrite() {return menu.slots.get(108).getItem().is(ModItems.BLANK_PATTERN.get()) && !menu.slots.get(109).hasItem() && hasInput() && hasResult();}
    private String status() {
        if(menu.slots.get(109).hasItem()) return "Заберите шаблон";
        if(!menu.slots.get(108).hasItem()) return "Нужна карточка";
        if(!menu.slots.get(108).getItem().is(ModItems.BLANK_PATTERN.get())) return "Замените карточку";
        if(!hasInput()) return "Задайте рецепт";
        if(!hasResult()) return menu.isProcessingMode()?"Задайте результат":"Рецепт не найден";
        return "Готово к записи";
    }
    @Override protected void containerTick() {super.containerTick();syncLayout();}
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float delta) {
        syncLayout();
        g.fillGradient(0,0,width,height,0xC0101010,0xD0101010);
        box(g,0,0,imageWidth,imageHeight,0xFF25272D,0xFF59616B);
        g.fill(leftPos+3,topPos+3,leftPos+325,topPos+20,0xFF191C22);
        box(g,8,50,312,78,0xFF191D24,0xFF39434F);
        box(g,186,132,134,96,0xFF1A2026,0xFF46535D);
        boolean mode=menu.isProcessingMode();
        for(int i=0;i<108;i++) {
            var p=PatternTerminalLayout.position(i,mode,inputRow,outputRow);
            if(p.visible()) box(g,p.x()-1,p.y()-1,18,18,0xFF101419,i<81?0xFF455360:0xFF5A8B86);
        }
        if(mode) {
            scroll(g,182,inputRow,dragInputs);scroll(g,310,outputRow,dragOutputs);
        }
        for(int i=108;i<146;i++) {
            var p=PatternTerminalLayout.position(i,mode,inputRow,outputRow);
            box(g,p.x()-1,p.y()-1,18,18,0xFF15181D,i<110?0xFF75AFA1:0xFF404650);
        }
        g.outline(leftPos+(mode?139:7),topPos+25,128,20,0xFF75B8C0);
    }
    private void box(GuiGraphicsExtractor g,int x,int y,int w,int h,int fill,int edge) {
        g.fill(leftPos+x,topPos+y,leftPos+x+w,topPos+y+h,fill);g.outline(leftPos+x,topPos+y,w,h,edge);
    }
    private void scroll(GuiGraphicsExtractor g,int x,int value,boolean dragging) {
        g.fill(leftPos+x,topPos+68,leftPos+x+5,topPos+122,0xFF303A43);
        int sy=68+value*39/6;g.fill(leftPos+x,topPos+sy,leftPos+x+5,topPos+sy+15,dragging?0xFF9BDDE0:0xFF668A96);
    }
    @Override protected void extractLabels(GuiGraphicsExtractor g,int mx,int my) {
        text(g,"Стол кодирования",8,7,290,0xFFE7BD6A);
        g.outline(leftPos+304,topPos+4,16,14,0xFF52616C);
        text(g,"?",309,7,8,0xFF8ACCB9);
        text(g,menu.isProcessingMode()?"Входы · образцы":"Рецепт · образцы",16,54,174,0xFF9BAAB8);
        text(g,"Результат",menu.isProcessingMode()?252:151,54,67,0xFF8ACCB9);
        text(g,"→",menu.isProcessingMode()?217:128,88,20,0xFF82C9BC);
        text(g,playerInventoryTitle.getString(),8,133,168,0xFF9BA2AD);
        text(g,"Карточка шаблона",194,137,118,0xFFD1D8E0);
        text(g,"→",233,159,18,0xFF7C9EAA);
        text(g,"Вход",204,174,42,0xFF8D9BA6);text(g,"Готовый",254,174,58,0xFF8ACCB9);
        text(g,status(),194,215,118,canWrite()?0xFF8ACCB9:0xFFABB2BF);
    }
    private void text(GuiGraphicsExtractor g,String value,int x,int y,int max,int color) {
        if(font.width(value)>max) value=font.plainSubstrByWidth(value,Math.max(0,max-font.width("…")))+"…";
        g.text(font,Component.literal(value),x,y,color,false);
    }
    @Override protected void extractTooltip(GuiGraphicsExtractor g,int mx,int my) {
        if(inside(mx,my,304,4,16,14)) {
            String info=menu.isProcessingMode()?"Образцы для машины. С предметом на курсоре: ЛКМ — количество стопки, ПКМ — один. Пустой курсор: ЛКМ +1, ПКМ −1; Shift изменяет по 10. Q очищает слот. Колёсико прокручивает входы и выходы отдельно."
                    :"Возьмите предмет на курсор и нажмите на ячейку рецепта. ПКМ очищает образец. Настоящие предметы остаются у вас.";
            g.setTooltipForNextFrame(font,font.split(Component.literal(info),Math.min(280,width-24)),mx,my);return;
        }
        if(inside(mx,my,194,211,118,15)) {
            g.setTooltipForNextFrame(font,font.split(Component.literal(status()+". Записанный шаблон загружает рецепт как образец. Для новой записи замените его пустой карточкой."),260),mx,my);return;
        }
        super.extractTooltip(g,mx,my);
    }
    private boolean inside(double x,double y,int rx,int ry,int w,int h) {return x>=leftPos+rx && x<leftPos+rx+w && y>=topPos+ry && y<topPos+ry+h;}
    @Override public boolean mouseScrolled(double x,double y,double sx,double sy) {
        if(menu.isProcessingMode() && inside(x,y,8,65,312,59)) {
            int d=sy<0?1:-1;if(x<leftPos+205) inputRow=Math.clamp(inputRow+d,0,6);else outputRow=Math.clamp(outputRow+d,0,6);
            syncLayout();return true;
        }
        return super.mouseScrolled(x,y,sx,sy);
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice) {
        if(menu.isProcessingMode() && e.button()==0) {
            dragInputs=inside(e.x(),e.y(),180,66,9,58);dragOutputs=inside(e.x(),e.y(),308,66,9,58);
            if(dragInputs||dragOutputs) {dragScroll(e.y());return true;}
        }
        return super.mouseClicked(e,twice);
    }
    private void dragScroll(double y) {
        int row=Math.clamp((int)Math.round((y-topPos-75.5)/39*6),0,6);
        if(dragInputs) inputRow=row;if(dragOutputs) outputRow=row;syncLayout();
    }
    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy) {
        if(dragInputs||dragOutputs) {dragScroll(e.y());return true;}return super.mouseDragged(e,dx,dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent e) {
        if(dragInputs||dragOutputs) {dragInputs=false;dragOutputs=false;return true;}return super.mouseReleased(e);
    }
}
