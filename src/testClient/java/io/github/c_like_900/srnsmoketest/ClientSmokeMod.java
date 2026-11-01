package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.monitor.*;
import io.github.c_like_900.simpleresourcenetwork.client.*;
import io.github.c_like_900.simpleresourcenetwork.blockentity.*;
import io.github.c_like_900.simpleresourcenetwork.init.*;
import io.github.c_like_900.simpleresourcenetwork.item.*;
import io.github.c_like_900.simpleresourcenetwork.menu.*;
import io.github.c_like_900.simpleresourcenetwork.filter.*;
import io.github.c_like_900.simpleresourcenetwork.progression.*;
import io.github.c_like_900.simpleresourcenetwork.network.payload.ControllerSnapshotPayload;
import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.block.StorageDrawerBlock;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import java.nio.file.*;
import java.util.*;

/** Runs through Minecraft screen APIs. Never reads or controls native application input. */
@Mod(value="srn_client_smoke",dist=Dist.CLIENT)
public final class ClientSmokeMod {
    private int ticks,step,checks;
    private boolean finished;
    private MonitorScreen monitor;
    private MonitorMenu monitorMenu;
    private final List<String> results=new ArrayList<>();
    public ClientSmokeMod() { NeoForge.EVENT_BUS.addListener(this::tick); }

    private void tick(ClientTickEvent.Post event) {
        Minecraft mc=Minecraft.getInstance();
        if(finished || mc.player==null || mc.level==null || ++ticks%10!=0) return;
        try {
            switch(step++) {
                case 0 -> {
                    var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),mc.level.registryAccess());
                    try {
                        buf.writeBlockPos(BlockPos.ZERO);buf.writeBlockPos(BlockPos.ZERO);buf.writeVarInt(0);
                        MonitorSettings.preset(0).write(buf);
                        monitorMenu=new MonitorMenu(190,mc.player.getInventory(),buf);
                    } finally {buf.release();}
                    monitor=new MonitorScreen(monitorMenu,mc.player.getInventory(),Component.literal("Монитор"));
                    mc.gui.setScreen(monitor);check(page().equals("OVERVIEW"),"monitor opens overview");
                }
                case 1 -> {shot("monitor-overview");button("Вид и масштаб");check(page().equals("PREVIEW"),"preview opens");}
                case 2 -> {shot("monitor-preview-100");escape();check(page().equals("OVERVIEW"),"Esc from preview returns overview (reported crash)");}
                case 3 -> {
                    button("Вид и масштаб");
                    var slider=monitor.children().stream().filter(AbstractSliderButton.class::isInstance).map(AbstractSliderButton.class::cast).findFirst().orElseThrow();
                    slider.mouseClicked(new MouseButtonEvent(slider.getX()+slider.getWidth()*.6,slider.getY()+8,new MouseButtonInfo(0,0)),false);
                    check((int)field(monitor,"scalePercent")>100,"slider changes draft scale");
                    monitor.resize(monitor.width,monitor.height);check(page().equals("PREVIEW"),"preview survives resize");
                }
                case 4 -> {shot("monitor-preview-scaled");escape();row();check(page().equals("EDITOR"),"row editor opens");}
                case 5 -> {shot("monitor-row-editor");buttonPrefix("Состояние сети");check(page().equals("SOURCE"),"source selector opens");}
                case 6 -> {shot("monitor-sources");escape();check(page().equals("EDITOR"),"source back preserves editor");buttonPrefix("Подпись и значение");}
                case 7 -> {shot("monitor-styles");escape();escape();check(page().equals("OVERVIEW"),"editor cancel returns overview");button("+ Добавить строку");button("Выбрать…");}
                case 8 -> {shot("monitor-items");escape();check(page().equals("EDITOR"),"item selector back preserves draft");escape();button("Вид и масштаб");}
                case 9 -> {
                    monitorMenu.receive(new MonitorMenuStatePayload(190,1,MonitorSettings.preset(1),"Настройки обновлены"));
                }
                case 10 -> {check(page().equals("OVERVIEW"),"server reply closes preview safely");button("Вид и масштаб");escape();check(page().equals("OVERVIEW"),"preview Esc after reply");openEncoder(false);}
                case 11 -> {shot("encoding-crafting");openEncoder(true);}
                case 12 -> {shot("encoding-processing");openVault(8);}
                case 13 -> {shot("vault-eight-patterns");check(((PatternStorageScreen)mc.gui.screen()).getMenu().getPageCount()==1,"eight templates hide second page");openVault(54);}
                case 14 -> {shot("vault-full-first-page");check(((PatternStorageScreen)mc.gui.screen()).getMenu().getPageCount()==2,"full page permits further insertion");openCrafter(false);}
                case 15 -> {shot("crafter-local-results");openCrafter(true);}
                case 16 -> {
                    shot("crafter-external-results");var screen=(CrafterScreen)mc.gui.screen();
                    screen.mouseScrolled((screen.width-176)/2d+15,(screen.height-234)/2d+60,0,-1);
                    check(screen.getMenu().getReferencedPage()==1,"external patterns beyond first 27 are reachable");
                }
                case 17 -> {shot("crafter-external-second-page");openController();}
                case 18 -> {shot("controller-energy-branches");controllerClick(16,54+4*21+5);check(field(mc.gui.screen(),"group")==DevelopmentBranch.CRAFTING,"controller selects crafting subsystem");}
                case 19 -> {shot("controller-crafting-branches");controllerClick(132,82);check(field(mc.gui.screen(),"selected")==DevelopmentAttribute.CRAFTING_SPEED,"speed track opens independently");}
                case 20 -> {shot("controller-speed-costs");mc.gui.screen().keyPressed(new KeyEvent(256,0,0));check(field(mc.gui.screen(),"selected")==null,"Esc returns to tracks without closing controller");controllerClick(132,176);check(field(mc.gui.screen(),"selected")==DevelopmentAttribute.PATTERN_CAPACITY,"pattern capacity is a separate track");}
                case 21 -> {shot("controller-pattern-costs");openGrid();}
                case 22 -> {
                    shot("grid-filters-left");var screen=(GridScreen)mc.gui.screen();var menu=screen.getMenu();
                    menu.terminalFilterState().select(filters().getFirst().id());
                    check(filteredCount(screen)==1,"chosen explicit log tag filters visible items");
                    var search=(net.minecraft.client.gui.components.EditBox)field(screen,"searchBox");
                    search.setValue("железо");check(filteredCount(screen)==0,"search is inside selected category");
                    search.setValue("");check(filteredCount(screen)==1 && menu.getStoredItems().size()==3,"display filter preserves raw network resources");
                    setField(screen,"scrollOffset",999);filteredCount(screen);
                    check((int)field(screen,"scrollOffset")==0,"shrinking list clamps real grid viewport");openFilters();
                }
                case 23 -> {shot("filter-manager");pressScreen("Настройки…");pressScreen("Удалить категорию…");check(field(mc.gui.screen(),"page").toString().equals("DELETE"),"category delete page opens");}
                case 24 -> {
                    var screen=(FilterManagerScreen)mc.gui.screen();
                    screen.getMenu().terminalFilterState().update("smoke/controller",2,List.of(),"Категория удалена другим игроком");
                }
                case 25 -> {check(field(mc.gui.screen(),"page").toString().equals("MAIN"),"deleted category exits delete page safely");shot("filter-deleted-remotely");openAutocraft();}
                case 26 -> {shot("autocraft-without-filters");setupWorld();}
                case 27,28 -> { /* Allow normal chunk and block-entity packets to reach the renderer. */ }
                case 29 -> {
                    check(mc.level.getBlockEntity(new BlockPos(30,100,0)) instanceof StorageDrawerBlockEntity drawer && drawer.getStoredCount()==906,"drawer count synced to client");
                    shot("drawer-count-in-world");
                    mc.getSingleplayerServer().execute(()->mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst().connection.teleport(33.5,99.35,-4.5,0,0));
                }
                case 30 -> { /* Camera teleport acknowledgement and chunk render. */ }
                case 31 -> {
                    var panel=(MonitorBlockEntity)mc.level.getBlockEntity(new BlockPos(32,100,0));
                    check(panel!=null && panel.getPanelWidth()==3 && panel.getPanelHeight()==2,"merged monitor geometry synced");
                    check(panel.getSettings().scalePercent()==175,"monitor scale synced to renderer");
                    shot("monitor-merged-in-world");
                }
                case 32 -> startWireless();
                case 33,35,37,39,41 -> { /* Normal network round trip and screen initialization. */ }
                case 34 -> {
                    check(mc.gui.screen() instanceof GridScreen && mc.player.containerMenu instanceof GridMenu,"real wireless opens crafting terminal");
                    shot("wireless-crafting-terminal");switchWireless(101);
                }
                case 36 -> {
                    check(mc.gui.screen() instanceof PatternTerminalScreen && mc.player.containerMenu instanceof PatternTerminalMenu,"wireless tab opens encoder without a physical table");
                    shot("wireless-pattern-encoder");switchWireless(102);
                }
                case 38 -> {
                    check(mc.gui.screen() instanceof AutocraftTerminalScreen && mc.player.containerMenu instanceof AutocraftTerminalMenu,"wireless tab opens jobs without physical job terminal");
                    shot("wireless-jobs");switchWireless(100);
                }
                case 40 -> {
                    check(mc.gui.screen() instanceof GridScreen,"wireless resource tab returns to crafting grid");
                    mc.getSingleplayerServer().execute(()->mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst().setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(Items.STICK)));
                }
                case 42 -> {check(mc.gui.screen()==null,"wireless closes when its exact held terminal is replaced");finish(mc,null);}
                default -> throw new AssertionError("Unexpected smoke step");
            }
        } catch(Throwable failure) {finish(mc,failure);}
    }
    private void openEncoder(boolean processing) {
        var mc=Minecraft.getInstance();var be=new PatternTerminalBlockEntity(BlockPos.ZERO,ModBlocks.PATTERN_TERMINAL.get().defaultBlockState());
        be.setLevel(mc.level);be.setProcessingMode(processing);
        var menu=new PatternTerminalMenu(191,mc.player.getInventory(),be);
        mc.gui.setScreen(new PatternTerminalScreen(menu,mc.player.getInventory(),Component.literal("Стол кодирования")));
    }
    private ItemStack pattern() {
        ItemStack p=new ItemStack(ModItems.CRAFTING_PATTERN.get());
        p.set(ModDataComponents.PATTERN_DATA.get(),new PatternData(List.of(new ItemStack(Items.OAK_LOG)),new ItemStack(Items.OAK_PLANKS,4),false));
        return p;
    }
    private void openVault(int count) {
        var mc=Minecraft.getInstance();var be=new PatternStorageBlockEntity(BlockPos.ZERO,ModBlocks.PATTERN_STORAGE.get().defaultBlockState());be.setLevel(mc.level);
        for(int i=0;i<count;i++) be.getInventory().setStackInSlot(i,pattern());
        var menu=new PatternStorageMenu(192,mc.player.getInventory(),be);
        mc.gui.setScreen(new PatternStorageScreen(menu,mc.player.getInventory(),Component.literal("Хранилище шаблонов")));
    }
    private void openCrafter(boolean external) {
        var mc=Minecraft.getInstance();var be=new CrafterBlockEntity(BlockPos.ZERO,ModBlocks.CRAFTER.get().defaultBlockState());be.setLevel(mc.level);
        be.getPatternInventory().setStackInSlot(0,pattern());
        var refs=new ArrayList<CrafterBlockEntity.ReferencedPatternRecord>();
        for(int i=0;i<28;i++) {
            ItemStack card=pattern();
            if(i==27) card.set(ModDataComponents.PATTERN_DATA.get(),new PatternData(List.of(new ItemStack(Items.IRON_BLOCK)),new ItemStack(Items.IRON_INGOT,9)));
            refs.add(new CrafterBlockEntity.ReferencedPatternRecord(BlockPos.ZERO,card));
        }
        var data=new SimpleContainerData(CrafterMenu.DATA_COUNT);data.set(5,external?27:9);
        var menu=new CrafterMenu(193,mc.player.getInventory(),be,data,refs);
        if(external) menu.setPatternTab(1);
        mc.gui.setScreen(new CrafterScreen(menu,mc.player.getInventory(),Component.literal("Поставщик шаблонов")));
        if(!external)check(menu.getActivePatternSlots()==9 && !menu.slots.get(9).mayPlace(pattern()),"client receives nine active slots and rejects locked insertion");
    }
    private void controllerClick(int x,int y) {
        Screen screen=Minecraft.getInstance().gui.screen();
        screen.mouseClicked(new MouseButtonEvent((screen.width-ControllerLayout.WIDTH)/2d+x,(screen.height-ControllerLayout.HEIGHT)/2d+y,new MouseButtonInfo(0,0)),false);
    }
    private void openController() {
        var mc=Minecraft.getInstance();var inv=mc.player.getInventory();
        var menu=new ControllerMenu(194,inv,(ControllerBlockEntity)null);
        List<DevelopmentView> branches=new ArrayList<>();
        for(var branch:DevelopmentAttribute.values()) branches.add(new DevelopmentView(0,DevelopmentConfig.maxLevel(branch),DevelopmentConfig.describe(branch,0),DevelopmentConfig.describe(branch,1),
                DevelopmentConfig.cost(branch,1).stream().map(s->new DevelopmentView.Cost(s,s.getCount(),s.is(Items.IRON_BLOCK)?3:0)).toList(),false,"Недостаточно ресурсов"));
        menu.applySnapshot(new ControllerSnapshotPayload(194,32489,50000,923,40,1,branches,""));
        mc.gui.setScreen(new ControllerScreen(menu,inv,Component.literal("Контроллер")));
    }
    private List<TerminalFilter> filters() {
        return List.of(new TerminalFilter("18b61543-86bf-4239-b9e5-2e0167fd4ad1","Стройматериалы","minecraft:bricks",0,List.of(new TerminalFilter.Rule(TerminalFilter.RuleType.TAG,"minecraft:logs",false))));
    }
    private void openGrid() {
        var mc=Minecraft.getInstance();var inv=mc.player.getInventory();var menu=new GridMenu(195,inv,(GridBlockEntity)null);
        menu.terminalFilterState().update("smoke/controller",1,filters(),"");
        menu.setClientStoredItems(List.of(new ItemStack(Items.COBBLESTONE,22000),new ItemStack(Items.OAK_LOG,906),new ItemStack(Items.IRON_INGOT,64)));
        mc.gui.setScreen(new GridScreen(menu,inv,Component.literal("Терминал")));
        check(menu.terminalFilterState().filters().size()==1,"initial categories available before first render");
    }
    private void openFilters() {
        var mc=Minecraft.getInstance();var inv=mc.player.getInventory();var menu=new FilterManagerMenu(196,inv,(ControllerBlockEntity)null);
        menu.terminalFilterState().update("smoke/controller",1,filters(),"");
        mc.gui.setScreen(new FilterManagerScreen(menu,inv,Component.literal("Фильтры сети")));
    }
    private void openAutocraft() {
        var mc=Minecraft.getInstance();var inv=mc.player.getInventory();var menu=new AutocraftTerminalMenu(197,inv,(AutocraftTerminalBlockEntity)null);
        mc.gui.setScreen(new AutocraftTerminalScreen(menu,inv,Component.literal("Монитор автокрафта")));
        check(!FilteredMenu.class.isAssignableFrom(menu.getClass()),"autocraft job monitor has no resource filter menu");
    }
    private void setupWorld() {
        var mc=Minecraft.getInstance();mc.gui.setScreen(null);
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            var level=server.overworld();
            var drawerPos=new BlockPos(30,100,0);
            level.removeBlock(drawerPos,false);
            level.setBlock(drawerPos,ModBlocks.STORAGE_DRAWER.get().defaultBlockState().setValue(StorageDrawerBlock.FACING,Direction.NORTH),Block.UPDATE_ALL);
            var drawer=(StorageDrawerBlockEntity)level.getBlockEntity(drawerPos);
            try(var tx=Transaction.openRoot()) {drawer.getItemHandler().insert(0,ItemResource.of(new ItemStack(Items.OAK_LOG)),906,tx);tx.commit();}
            var controllerPos=new BlockPos(31,100,0);
            level.removeBlock(controllerPos,false);
            level.setBlock(controllerPos,ModBlocks.CONTROLLER.get().defaultBlockState(),Block.UPDATE_ALL);
            ((ControllerBlockEntity)level.getBlockEntity(controllerPos)).getEnergyStorage().receiveEnergy(50000,false);
            for(int x=32;x<35;x++) for(int y=100;y<102;y++) level.setBlock(new BlockPos(x,y,0),MonitorFeature.BLOCK.get().defaultBlockState().setValue(MonitorBlock.FACING,Direction.NORTH),Block.UPDATE_ALL);
            var panel=(MonitorBlockEntity)level.getBlockEntity(new BlockPos(32,100,0));panel.serverTick();
            panel.resolveAnchor().updateSettings(new MonitorSettings(List.of(MonitorSettings.widget(MonitorSettings.STATUS,MonitorSettings.LABEL),
                    MonitorSettings.widget(MonitorSettings.ITEM,MonitorSettings.ICON).withItem("minecraft:oak_log"),
                    MonitorSettings.widget(MonitorSettings.ENERGY,MonitorSettings.BAR)),175),panel.resolveAnchor().getSettingsRevision());
            var player=server.getPlayerList().getPlayers().getFirst();player.setGameMode(GameType.SPECTATOR);
            player.connection.teleport(30.5,98.88,-2.4,0,0);
        });
    }
    private void startWireless() {
        var server=Minecraft.getInstance().getSingleplayerServer();
        server.execute(()->{
            var player=server.getPlayerList().getPlayers().getFirst();var pos=new BlockPos(31,100,0);
            player.setGameMode(GameType.CREATIVE);player.getAbilities().flying=true;player.onUpdateAbilities();
            var terminal=new ItemStack(ModItems.WIRELESS_TERMINAL.get());
            terminal.set(ModDataComponents.NETWORK_LINK.get(),new NetworkLinkData(pos,server.overworld().dimension().identifier().toString()));
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,terminal);
            ((WirelessTerminalItem)terminal.getItem()).openMode(player,terminal,server.overworld(),pos,0);
        });
    }
    private void switchWireless(int button) {
        var mc=Minecraft.getInstance();mc.gameMode.handleInventoryButtonClick(mc.player.containerMenu.containerId,button);
    }
    private void row() {
        monitor.mouseClicked(new MouseButtonEvent((monitor.width-352)/2d+20,(monitor.height-238)/2d+82,new MouseButtonInfo(0,0)),false);
    }
    private void escape() {monitor.keyPressed(new KeyEvent(256,0,0));}
    private String page() {return field(monitor,"page").toString();}
    private static Object field(Object object,String name) {
        try {var f=object.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(object);}
        catch(ReflectiveOperationException e) {throw new AssertionError(e);}
    }
    private static void setField(Object object,String name,Object value) {
        try {var f=object.getClass().getDeclaredField(name);f.setAccessible(true);f.set(object,value);}
        catch(ReflectiveOperationException e) {throw new AssertionError(e);}
    }
    private static int filteredCount(GridScreen screen) {
        try {var m=GridScreen.class.getDeclaredMethod("getFilteredEntries");m.setAccessible(true);return ((List<?>)m.invoke(screen)).size();}
        catch(ReflectiveOperationException e) {throw new AssertionError(e);}
    }
    private void button(String label) {press(label,false);}
    private void buttonPrefix(String label) {press(label,true);}
    private void press(String label,boolean prefix) {
        pressOn(monitor,label,prefix);
    }
    private void pressScreen(String label) {pressOn(Minecraft.getInstance().gui.screen(),label,false);}
    private void pressOn(Screen screen,String label,boolean prefix) {
        var button=screen.children().stream().filter(DarkButton.class::isInstance).map(DarkButton.class::cast)
                .filter(b->prefix?b.getMessage().getString().startsWith(label):b.getMessage().getString().equals(label)).findFirst().orElseThrow(()->new AssertionError("Missing button: "+label));
        check(button.active,"button enabled: "+label);button.mouseClicked(new MouseButtonEvent(button.getX()+2,button.getY()+2,new MouseButtonInfo(0,0)),false);
    }
    private void shot(String name) {
        var mc=Minecraft.getInstance();
        if(mc.gui.screen()!=null) for(var child:mc.gui.screen().children()) if(child instanceof DarkButton button) {
            check(mc.font.width(button.getMessage())<=button.getWidth()-6,"button text fits: "+button.getMessage().getString());
            check(button.getX()>=0 && button.getY()>=0 && button.getRight()<=mc.gui.screen().width && button.getBottom()<=mc.gui.screen().height,"button inside screen");
        }
        Screenshot.grab(mc.gameDirectory,name+".png",mc.gameRenderer.mainRenderTarget(),1,ignored->{});
    }
    private void check(boolean ok,String what) {checks++;if(!ok)throw new AssertionError(what);results.add("PASS "+what);}
    private void finish(Minecraft mc,Throwable failure) {
        finished=true;
        try {
            if(failure!=null) {var out=new java.io.StringWriter();failure.printStackTrace(new java.io.PrintWriter(out));results.add(out.toString());}
            Files.writeString(mc.gameDirectory.toPath().resolve("client-result.txt"),(failure==null?"PASS: ":"FAIL: ")+checks+" client checks\n"+String.join("\n",results));
        } catch(Exception e) {throw new RuntimeException(e);}
        mc.stop();
    }
}
