package io.github.c_like_900.simpleresourcenetwork.monitor;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorNavigation.Page;

/** Overview and focused row editor. Every selector opens an explicit list of choices. */
public class MonitorScreen extends AbstractContainerScreen<MonitorMenu> {
    private static final int WIDTH=352, HEIGHT=238;
    private static final String[] SOURCES={"Состояние сети","Запас энергии","Количество предмета","Устройства","Задания крафта","Очередь крафта","Прогресс крафта","Ёмкость энергии","Расход энергии"};
    private static final String[] SOURCE_HELP={"Работа сети, питание и ошибки контроллера","Количество FE в энергобуфере","Количество выбранного предмета во всех хранилищах","Число подключённых устройств","Текущие заказы автокрафта","Число ожидающих заданий","Общий прогресс заказов","Максимальный запас FE","Расход сети в FE за тик"};
    private static final String[] STYLES={"Подпись и значение","Иконка предмета","Строка списка","Полоса прогресса"};
    private static final String[] STYLE_HELP={"Например: «Устройства: 40»","Значение с маленькой иконкой слева","Для автокрафта — список заказов","Число и шкала заполнения под ним"};
    private static final String[] PRESETS={"Сводка","Энергия","Запасы","Автокрафт"};
    private record Choice(String id,String name,ItemStack stack) {}
    private final Inventory inventory;
    private List<MonitorSettings.Widget> rows;
    private MonitorSettings.Widget edit;
    private Page page=Page.OVERVIEW;
    private boolean newRow,dirty,saving;
    private int selected,rowOffset,itemOffset,expectedRevision,replySerial;
    private int scalePercent;
    private EditBox labelBox,targetBox,searchBox;
    private List<Choice> choices,matches=List.of();
    private String query,message="";

    public MonitorScreen(MonitorMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title,WIDTH,HEIGHT); this.inventory=inventory;
        rows=new ArrayList<>(menu.getSettings().widgets()); expectedRevision=menu.getRevision();
        scalePercent=menu.getSettings().scalePercent();
    }
    @Override protected void init() {
        page=MonitorNavigation.resolve(page,edit!=null);
        if(page==Page.EDITOR && labelBox!=null) readEditor();
        super.init(); labelBox=null; targetBox=null; searchBox=null;
        switch(page) {
            case OVERVIEW -> overviewWidgets();
            case EDITOR -> editorWidgets();
            case SOURCE,STYLE -> button("Отмена",8,214,100,()->show(Page.EDITOR));
            case ITEM -> itemWidgets();
            case PREVIEW -> previewWidgets();
        }
    }
    private void overviewWidgets() {
        for(int i=0;i<4;i++) {
            int preset=i;
            DarkButton presetButton=button(PRESETS[i],8+i*85,36,81,()->{
                rows=new ArrayList<>(MonitorSettings.preset(preset).widgets()); rowOffset=0; dirty=true;
                message="Оформление выбрано. Нажмите «Сохранить»."; refreshPage();
            });
            presetButton.active=!saving;
            presetButton.setTooltip(Tooltip.create(Component.literal(switch(preset) {
                case 1 -> "Запас, ёмкость и расход энергии";
                case 2 -> "Запасы: выберите предмет в настройке каждой строки";
                case 3 -> "Заказы, очередь и прогресс автокрафта";
                default -> "Состояние, энергия, устройства и заказы";
            })));
        }
        button("+ Добавить строку",8,184,160,()->{
            newRow=true; selected=rows.size(); edit=MonitorSettings.widget(MonitorSettings.ITEM,MonitorSettings.ICON);
            message=""; show(Page.EDITOR);
        }).active=rows.size()<MonitorSettings.MAX_WIDGETS && !saving;
        button("Закрыть",8,214,100,this::onClose);
        button("Вид и масштаб",180,184,164,()->show(Page.PREVIEW)).active=!saving;
        button(saving ? "Сохраняю…" : "Сохранить",244,214,100,()->{
            saving=true; message="Ожидание ответа сервера…";
            ClientPacketDistributor.sendToServer(new MonitorSettingsPayload(menu.containerId,menu.getAnchorPos(),expectedRevision,new MonitorSettings(rows,scalePercent)));
            refreshPage();
        }).active=dirty && !saving;
    }
    private void editorWidgets() {
        button(SOURCES[edit.source()]+"  >",12,40,328,()->{ if(readEditor()) show(Page.SOURCE); });
        button(STYLES[edit.style()]+"  >",12,80,328,()->{ if(readEditor()) show(Page.STYLE); });
        labelBox=box(12,120,328,"Подпись",48); labelBox.setValue(edit.label());
        labelBox.setHint(Component.literal("Автоматически по источнику"));
        labelBox.setTooltip(Tooltip.create(Component.literal("Необязательно. Пустая подпись заменяется названием источника или предмета.")));
        if(needsItem()) button("Выбрать…",248,158,92,()->{ if(readEditor()) { itemOffset=0; query=null; show(Page.ITEM); } });
        if(needsTarget()) {
            targetBox=box(228,needsItem() ? 182 : 158,112,"Полная шкала при",10);
            targetBox.setValue(Integer.toString(edit.target()));
            targetBox.setTooltip(Tooltip.create(Component.literal("Положительное число. Цель 128 означает полную шкалу при 128 предметах.")));
        }
        button("Отмена",8,214,100,()->{ edit=null; message=""; show(Page.OVERVIEW); });
        if(!newRow) {
            button("Удалить строку",120,214,116,()->{
                rows.remove(selected); dirty=true; edit=null; rowOffset=Math.min(rowOffset,Math.max(0,rows.size()-4));
                message="Строка удалена. Нажмите «Сохранить»."; show(Page.OVERVIEW);
            }).active=rows.size()>1;
        }
        button("Готово",244,214,100,()->{
            if(!readEditor()) return;
            if(newRow) rows.add(edit); else rows.set(selected,edit);
            dirty=true; edit=null; message="Строка настроена. Нажмите «Сохранить»."; show(Page.OVERVIEW);
        });
    }
    private void itemWidgets() {
        searchBox=box(12,30,328,"Поиск предмета",64);
        searchBox.setHint(Component.literal("Название или идентификатор предмета")); searchBox.setResponder(s->itemOffset=0);
        button("Назад",8,214,100,()->show(Page.EDITOR));
        button("Из руки",120,214,116,()->{
            ItemStack held=inventory.player.getMainHandItem();
            if(!held.isEmpty()) { edit=edit.withItem(BuiltInRegistries.ITEM.getKey(held.getItem()).toString()); show(Page.EDITOR); }
        }).active=!inventory.player.getMainHandItem().isEmpty();
        button("<",248,214,42,()->itemOffset=Math.max(0,itemOffset-6));
        button(">",298,214,42,()->itemOffset=Math.min(Math.max(0,matchingItems().size()-6),itemOffset+6));
    }
    private void previewWidgets() {
        addRenderableWidget(new AbstractSliderButton(leftPos+8,topPos+30,336,18,
                Component.literal("Размер: "+scalePercent+"%"),(scalePercent-50)/250d) {
            @Override protected void updateMessage() { setMessage(Component.literal("Размер: "+scalePercent+"%")); }
            @Override protected void applyValue() {
                int next=50+(int)Math.round(value*50)*5;
                if(next!=scalePercent) { scalePercent=next; dirty=true; }
            }
        });
        button("Назад",8,214,100,()->show(Page.OVERVIEW));
        button("100%",244,214,100,()->{ scalePercent=100; dirty=true; refreshPage(); });
    }
    private DarkButton button(String value,int x,int y,int w,Runnable action) {
        DarkButton b=addRenderableWidget(DarkButton.builder(Component.literal(fit(value,w-8)),ignored->action.run()).bounds(leftPos+x,topPos+y,w,18).build());
        if(font.width(value)>w-8) b.setTooltip(Tooltip.create(Component.literal(value)));
        return b;
    }
    private EditBox box(int x,int y,int w,String name,int limit) {
        EditBox b=addRenderableWidget(new EditBox(font,leftPos+x,topPos+y,w,18,Component.literal(name))); b.setMaxLength(limit); return b;
    }
    private boolean needsItem() { return edit.source()==MonitorSettings.ITEM || edit.style()==MonitorSettings.ICON; }
    private boolean needsTarget() {
        return edit.style()==MonitorSettings.BAR && switch(edit.source()) {
            case MonitorSettings.ITEM,MonitorSettings.DEVICES,MonitorSettings.QUEUE,MonitorSettings.CAPACITY,MonitorSettings.DRAIN -> true;
            default -> false;
        };
    }
    private boolean readEditor() {
        if(edit==null) return true;
        if(labelBox!=null) edit=edit.withLabel(labelBox.getValue().replace('\n',' ').replace('\r',' '));
        if(targetBox!=null) try { edit=edit.withTarget(Integer.parseInt(targetBox.getValue())); }
        catch(IllegalArgumentException e) { message="Цель шкалы должна быть числом больше нуля."; return false; }
        message=""; return true;
    }
    private void show(Page next) { page=MonitorNavigation.resolve(next,edit!=null); refreshPage(); }
    private void refreshPage() { clearWidgets(); init(); }
    private List<Choice> matchingItems() {
        if(choices==null) {
            choices=new ArrayList<>();
            BuiltInRegistries.ITEM.forEach(item->{ if(item!=Items.AIR) {
                ItemStack stack=new ItemStack(item); choices.add(new Choice(BuiltInRegistries.ITEM.getKey(item).toString(),stack.getHoverName().getString(),stack));
            }});
            choices.sort(Comparator.comparing(Choice::name,String.CASE_INSENSITIVE_ORDER).thenComparing(Choice::id));
        }
        String value=searchBox==null ? "" : searchBox.getValue().strip().toLowerCase(Locale.ROOT);
        if(!value.equals(query)) {
            query=value; matches=choices.stream().filter(c->value.isEmpty() || c.name().toLowerCase(Locale.ROOT).contains(value) || c.id().contains(value)).toList();
        }
        return matches;
    }
    @Override protected void containerTick() {
        super.containerTick();
        if(replySerial!=menu.getReplySerial()) {
            replySerial=menu.getReplySerial(); expectedRevision=menu.getRevision(); rows=new ArrayList<>(menu.getSettings().widgets());
            scalePercent=menu.getSettings().scalePercent();
            dirty=false; saving=false; edit=null; rowOffset=Math.min(rowOffset,Math.max(0,rows.size()-4)); message=menu.getMessage(); show(Page.OVERVIEW);
        }
    }
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float delta) {
        g.fillGradient(0,0,width,height,0xC0101010,0xD0101010); g.fill(leftPos,topPos,leftPos+WIDTH,topPos+HEIGHT,0xFF24262C);
        g.outline(leftPos,topPos,WIDTH,HEIGHT,0xFF555D66); g.fill(leftPos+4,topPos+4,leftPos+WIDTH-4,topPos+20,0xFF191C22);
        switch(page) {
            case OVERVIEW -> drawOverview(g,mx,my);
            case SOURCE,STYLE -> drawChoices(g,mx,my);
            case ITEM -> drawItems(g,mx,my);
            case PREVIEW -> {
                drawPreview(g);
                if(inside(mx,my,8,53,336,11)) {
                    var snapshot=previewSnapshot();
                    List<Component> lines=new ArrayList<>();
                    lines.add(Component.literal(snapshot.status()));
                    for(var row:snapshot.rows()) lines.add(Component.literal((row.label().isEmpty()?MonitorSamples.itemName(row.item()):row.label())+": "+row.detail()));
                    lines.add(Component.literal("Если строки не помещаются, уменьшите размер или расширьте панель."));
                    tooltip(g,lines,mx,my);
                }
            }
            case EDITOR -> { if(needsItem()) {
                Identifier id=Identifier.tryParse(edit.item()); ItemStack stack=id==null ? ItemStack.EMPTY : BuiltInRegistries.ITEM.getOptional(id).map(ItemStack::new).orElse(ItemStack.EMPTY);
                g.item(stack,leftPos+14,topPos+159); text(g,MonitorSamples.itemName(edit.item()),36,163,204,0xFFE8EDF2);
                if(inside(mx,my,12,156,232,22)) tooltip(g,List.of(Component.literal(MonitorSamples.itemName(edit.item())),Component.literal(edit.item())),mx,my);
            }}
        }
        drawLabels(g,mx,my);
    }
    private MonitorSnapshot previewSnapshot() {
        var anchor=menu.getAnchor();
        if(anchor!=null && rows.equals(menu.getSettings().widgets())) return anchor.getSnapshot();
        List<MonitorSnapshot.Row> samples=new ArrayList<>();
        for(var row:rows) {
            String value=switch(row.source()) {
                case MonitorSettings.ENERGY -> "32 000 / 50 000 FE";
                case MonitorSettings.ITEM -> "1 024";
                case MonitorSettings.DEVICES -> "39";
                case MonitorSettings.CRAFTS -> "2";
                case MonitorSettings.QUEUE -> "1";
                case MonitorSettings.PROGRESS -> "65%";
                case MonitorSettings.CAPACITY -> "50 000 FE";
                case MonitorSettings.DRAIN -> "80 FE/т";
                default -> "Сеть активна";
            };
            String label=row.label().isEmpty()?(row.source()==MonitorSettings.ITEM?MonitorSamples.itemName(row.item()):SOURCES[row.source()]):row.label();
            samples.add(new MonitorSnapshot.Row(label,value,row.item(),.65f,row.style()));
        }
        return new MonitorSnapshot("Сеть активна",true,samples);
    }
    private void drawPreview(GuiGraphicsExtractor g) {
        var anchor=menu.getAnchor();
        boolean live=anchor!=null && rows.equals(menu.getSettings().widgets());
        int bw=anchor==null?1:anchor.getPanelWidth(),bh=anchor==null?1:anchor.getPanelHeight();
        var snapshot=previewSnapshot();
        var layout=MonitorTextLayout.measure(bw,bh,snapshot.rows().stream()
                .mapToInt(row->MonitorTextLayout.rowHeight(row.style())).toArray(),scalePercent);
        label(g,(live?"Текущие показания":"Пример данных")+" · панель "+bw+"×"+bh,8,53,336);
        g.fill(leftPos+8,topPos+65,leftPos+344,topPos+201,0xFF12151A);
        float zoom=Math.min(328f/layout.width(),128f/layout.height());
        float px=leftPos+(WIDTH-layout.width()*zoom)/2,py=topPos+68+(130-layout.height()*zoom)/2;
        g.pose().pushMatrix();
        g.pose().translate(px,py).scale(zoom,zoom);
        int pw=(int)layout.width(),ph=(int)layout.height();
        g.fill(0,0,pw,ph,0xFF101820);
        g.fill(1,1,pw-1,14,snapshot.active()?0xFF173640:0xFF46282A);
        g.text(font,Component.literal(fit(snapshot.status(),pw-8)),4,3,snapshot.active()?0xFF81EBEC:0xFFFFB0A0,false);
        for(var cell:layout.cells()) {
            var row=snapshot.rows().get(cell.row()); int x=(int)cell.x(),y=(int)cell.y(),w=(int)cell.width();
            if(cell.row()%2==0) g.fill(x-2,y-2,x+w+2,y+(int)cell.height()-2,0xFF17212A);
            int tx=x;
            Identifier item=Identifier.tryParse(row.item());
            if(row.style()==MonitorSettings.ICON && item!=null && BuiltInRegistries.ITEM.containsKey(item)) {
                g.pose().pushMatrix(); g.pose().translate(x,y).scale(.875f,.875f);
                g.item(new ItemStack(BuiltInRegistries.ITEM.getValue(item)),0,0); g.pose().popMatrix(); tx+=20;
            }
            String name=row.label().isEmpty()?MonitorSamples.itemName(row.item()):row.label();
            g.text(font,Component.literal(fit(name+": "+row.value(),x+w-tx)),tx,y,0xFFE7EDF3,false);
            if(row.style()==MonitorSettings.BAR) {
                g.fill(x,y+11,x+w,y+16,0xFF34424E);
                int fill=(int)(w*Math.clamp(row.progress(),0,1));
                if(fill>0) g.fill(x,y+11,x+fill,y+16,0xFF42C9A0);
            }
        }
        if(layout.hidden()>0) g.text(font,Component.literal(fit("Ещё строк: "+layout.hidden(),(int)layout.footerWidth())),
                (int)layout.footerX(),ph-12,0xFF91A1AF,false);
        g.pose().popMatrix();
        label(g,"Нажмите «Назад», затем «Сохранить» для применения",8,203,336);
    }
    private void drawOverview(GuiGraphicsExtractor g,int mx,int my) {
        rowOffset=Math.clamp(rowOffset,0,Math.max(0,rows.size()-4));
        for(int i=0;i<4 && i+rowOffset<rows.size();i++) {
            int index=i+rowOffset,y=78+i*25; var w=rows.get(index); boolean hover=inside(mx,my,8,y,336,24);
            g.fill(leftPos+8,topPos+y,leftPos+344,topPos+y+24,hover ? 0xFF33464F : 0xFF191D23);
            if(hover) g.outline(leftPos+8,topPos+y,336,24,0xFF5CA9B5);
            text(g,(index+1)+". "+(w.label().isEmpty() ? SOURCES[w.source()] : w.label()),14,y+3,310,0xFFE8EDF2);
            text(g,STYLES[w.style()]+(w.source()==MonitorSettings.ITEM ? " · "+MonitorSamples.itemName(w.item()) : ""),14,y+14,310,0xFF9AA8B4);
            text(g,">",330,y+8,10,0xFF80CBD2);
            if(hover) {
                List<Component> lines=new ArrayList<>(List.of(Component.literal("Нажмите для настройки строки"),Component.literal(SOURCES[w.source()]+" · "+STYLES[w.style()]),Component.literal(w.label().isEmpty() ? "Автоматическая подпись" : w.label())));
                if(w.source()==MonitorSettings.ITEM || w.style()==MonitorSettings.ICON) lines.add(Component.literal(MonitorSamples.itemName(w.item())+" · "+w.item()));
                tooltip(g,lines,mx,my);
            }
        }
    }
    private void drawChoices(GuiGraphicsExtractor g,int mx,int my) {
        int count=page==Page.SOURCE ? SOURCES.length : STYLES.length,h=page==Page.SOURCE ? 18 : 36;
        for(int i=0;i<count;i++) {
            int y=40+i*h; boolean current=(page==Page.SOURCE ? edit.source() : edit.style())==i,hover=inside(mx,my,12,y,328,h-1);
            g.fill(leftPos+12,topPos+y,leftPos+340,topPos+y+h-1,current ? 0xFF2D4650 : hover ? 0xFF303941 : 0xFF191D23);
            String name=page==Page.SOURCE ? SOURCES[i] : STYLES[i],help=page==Page.SOURCE ? SOURCE_HELP[i] : STYLE_HELP[i];
            text(g,(current ? "> " : "  ")+name,18,y+4,310,current ? 0xFF83DEE2 : 0xFFE8EDF2);
            if(page==Page.STYLE) text(g,help,30,y+18,304,0xFF9AA8B4);
            if(hover) tooltip(g,List.of(Component.literal(name),Component.literal(help)),mx,my);
        }
    }
    private void drawItems(GuiGraphicsExtractor g,int mx,int my) {
        var items=matchingItems(); itemOffset=Math.clamp(itemOffset,0,Math.max(0,items.size()-6));
        for(int i=0;i<6 && i+itemOffset<items.size();i++) {
            Choice item=items.get(i+itemOffset); int y=54+i*23; boolean hover=inside(mx,my,12,y,328,22);
            g.fill(leftPos+12,topPos+y,leftPos+340,topPos+y+22,hover ? 0xFF33464F : 0xFF191D23);
            g.item(item.stack(),leftPos+16,topPos+y+3); text(g,item.name(),38,y+7,296,0xFFE8EDF2);
            if(hover) tooltip(g,List.of(Component.literal(item.name()),Component.literal(item.id())),mx,my);
        }
        text(g,items.isEmpty() ? "Предметы не найдены" : (itemOffset+1)+"–"+Math.min(itemOffset+6,items.size())+" из "+items.size(),12,199,328,0xFF9AA8B4);
    }
    @Override protected void extractLabels(GuiGraphicsExtractor g,int mx,int my) { /* Custom labels use screen coordinates in extractBackground. */ }
    private void drawLabels(GuiGraphicsExtractor g,int mx,int my) {
        String heading=switch(page) {
            case OVERVIEW -> "Информационный монитор";
            case EDITOR -> newRow ? "Новая строка" : "Настройка строки "+(selected+1);
            case SOURCE -> "Выберите источник данных";
            case STYLE -> "Выберите вид отображения";
            case ITEM -> "Выберите предмет для строки";
            case PREVIEW -> "Вид и масштаб · предпросмотр";
        };
        var anchor=menu.getAnchor(); if(page==Page.OVERVIEW && anchor!=null) heading+=" · "+anchor.getPanelWidth()+"×"+anchor.getPanelHeight();
        text(g,heading,8,8,336,0xFF7FD9E0);
        if(page==Page.OVERVIEW) {
            label(g,"Готовое оформление",8,24,220); label(g,"Строки экрана · нажмите для настройки",8,65,276); label(g,rows.size()+"/8",304,65,40);
            if(dirty) label(g,"Есть изменения",120,219,116);
        } else if(page==Page.EDITOR) {
            label(g,"Что показывать",12,28,328); label(g,"Как показывать",12,68,328); label(g,"Подпись · необязательно",12,108,328);
            if(needsItem()) label(g,"Предмет для подсчёта / иконки",12,146,328);
            if(needsTarget()) label(g,"Полная шкала при",12,needsItem() ? 187 : 163,210);
            else if(!needsItem()) label(g,edit.style()==MonitorSettings.BAR ? "Шкала рассчитывается по данным сети" : "Пустая подпись берётся из источника",12,160,328);
        }
        if(!message.isEmpty() && (page==Page.OVERVIEW || page==Page.EDITOR)) {
            text(g,message,8,202,336,message.startsWith("Цель") ? 0xFFFF9494 : 0xFFB7BEC7);
            if(inside(mx,my,8,199,336,12)) tooltip(g,List.of(Component.literal(message)),mx,my);
        }
        if(page==Page.OVERVIEW && inside(mx,my,4,4,344,16) && anchor!=null) {
            List<Component> lines=new ArrayList<>();
            lines.add(Component.literal(anchor.isRectangular() ? anchor.getSnapshot().status() : "Соберите сплошной прямоугольник до 8×8. Все блоки должны смотреть в одну сторону."));
            lines.add(Component.literal("Размер: "+scalePercent+"%. Настройка — «Вид и масштаб»."));
            for(var row:anchor.getSnapshot().rows()) lines.add(Component.literal((row.label().isEmpty() ? MonitorSamples.itemName(row.item()) : row.label())+": "+row.detail()));
            tooltip(g,lines,mx,my);
        }
    }
    private void label(GuiGraphicsExtractor g,String value,int x,int y,int limit) { text(g,value,x,y,limit,0xFF9AA8B4); }
    private void text(GuiGraphicsExtractor g,String value,int x,int y,int limit,int color) { g.text(font,Component.literal(fit(value,limit)),leftPos+x,topPos+y,color,false); }
    private String fit(String value,int limit) {
        if(font.width(value)<=limit) return value;
        return font.width("…")>limit?font.plainSubstrByWidth(value,Math.max(0,limit))
                :font.plainSubstrByWidth(value,Math.max(0,limit-font.width("…")))+"…";
    }
    private void tooltip(GuiGraphicsExtractor g,List<Component> lines,int mx,int my) { g.setTooltipForNextFrame(font,lines.stream().flatMap(line->font.split(line,Math.max(80,Math.min(280,width-24))).stream()).toList(),mx,my); }
    private boolean inside(double mx,double my,int x,int y,int w,int h) { return mx>=leftPos+x && mx<leftPos+x+w && my>=topPos+y && my<topPos+y+h; }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean doubleClick) {
        if(e.button()==0) {
            if(page==Page.OVERVIEW && !saving && inside(e.x(),e.y(),8,78,336,100)) {
                int index=rowOffset+(int)(e.y()-topPos-78)/25;
                if(index<rows.size()) { selected=index; newRow=false; edit=rows.get(index); message=""; show(Page.EDITOR); } return true;
            }
            if(page==Page.SOURCE || page==Page.STYLE) {
                int h=page==Page.SOURCE ? 18 : 36,count=page==Page.SOURCE ? SOURCES.length : STYLES.length;
                if(inside(e.x(),e.y(),12,40,328,h*count)) { int index=(int)(e.y()-topPos-40)/h; edit=page==Page.SOURCE ? edit.withSource(index) : edit.withStyle(index); show(Page.EDITOR); return true; }
            }
            if(page==Page.ITEM && inside(e.x(),e.y(),12,54,328,138)) {
                int index=itemOffset+(int)(e.y()-topPos-54)/23;
                if(index<matchingItems().size()) { edit=edit.withItem(matchingItems().get(index).id()); show(Page.EDITOR); } return true;
            }
        }
        return super.mouseClicked(e,doubleClick);
    }
    @Override public boolean mouseScrolled(double mx,double my,double sx,double sy) {
        if(page==Page.OVERVIEW && inside(mx,my,8,78,336,100)) { rowOffset=Math.clamp(rowOffset+(sy<0 ? 1 : -1),0,Math.max(0,rows.size()-4)); return true; }
        if(page==Page.ITEM) { itemOffset=Math.clamp(itemOffset+(sy<0 ? 1 : -1),0,Math.max(0,matchingItems().size()-6)); return true; }
        return super.mouseScrolled(mx,my,sx,sy);
    }
    @Override public boolean keyPressed(KeyEvent e) {
        if(e.key()==256 && page!=Page.OVERVIEW) {
            Page previous=page;
            Page next=MonitorNavigation.back(page,edit!=null);
            if(previous==Page.EDITOR || next==Page.OVERVIEW) { edit=null; message=""; }
            show(next);
            return true;
        }
        for(EditBox box:new EditBox[]{labelBox,targetBox,searchBox}) if(box!=null && box.isFocused()) { box.keyPressed(e); return true; }
        return super.keyPressed(e);
    }
    @Override public boolean charTyped(CharacterEvent e) {
        for(EditBox box:new EditBox[]{labelBox,targetBox,searchBox}) if(box!=null && box.isFocused()) return box.charTyped(e);
        return super.charTyped(e);
    }
}
