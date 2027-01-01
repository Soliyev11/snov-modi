package uz.sinov;

import java.util.*;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.command.*;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.*;
import net.minecraft.entity.item.*;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.init.*;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.*;
import net.minecraft.network.play.server.SPacketTitle;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.*;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.items.ItemHandlerHelper;

@Mod(modid = "sinov", name = "Sinovlar", version = "1.0", acceptableRemoteVersions = "*")
public class SinovMod {
    static final Random R = new Random();
    static EntityPlayerMP p;
    static WorldServer w;

    static class Ev { String name; boolean good; Runnable act;
        Ev(String n, boolean g, Runnable a) { name = n; good = g; act = a; } }
    static class Task { long at; UUID id; Runnable r; }
    static class Tmp { WorldServer world; BlockPos pos; IBlockState old; long until; }

    static final List<Ev> EVENTS = new ArrayList<>();
    static final Map<UUID, Integer> PLAYERS = new HashMap<>();   // interval (tick)
    static final Map<UUID, Long> NEXT = new HashMap<>();
    static List<Task> TASKS = new ArrayList<>();
    static final Map<String, Tmp> TEMP = new HashMap<>();
    static final Deque<Ev> DECK = new ArrayDeque<>();
    static long tick;

    @Mod.EventHandler
    public void init(FMLInitializationEvent e) {
        MinecraftForge.EVENT_BUS.register(this);
        bad();
        good();
    }

    @Mod.EventHandler
    public void serverStart(FMLServerStartingEvent e) {
        e.registerServerCommand(new Cmd("boshla"));
        e.registerServerCommand(new Cmd("toxta"));
        e.registerServerCommand(new Cmd("sinov"));
    }

    @Mod.EventHandler
    public void serverStop(FMLServerStoppingEvent e) {
        for (Tmp t : TEMP.values()) t.world.setBlockState(t.pos, t.old, 3);
        TEMP.clear(); TASKS.clear(); PLAYERS.clear(); NEXT.clear();
    }

    static class Cmd extends CommandBase {
        final String n;
        Cmd(String n) { this.n = n; }
        @Override public String getName() { return n; }
        @Override public String getUsage(ICommandSender s) { return "/" + n; }
        @Override public int getRequiredPermissionLevel() { return 0; }
        @Override public boolean checkPermission(MinecraftServer sv, ICommandSender s) { return true; }
        @Override public void execute(MinecraftServer sv, ICommandSender s, String[] a) throws CommandException {
            EntityPlayerMP pl = getCommandSenderAsPlayer(s);
            UUID id = pl.getUniqueID();
            p = pl; w = pl.getServerWorld();
            if (n.equals("boshla")) {
                int sec = a.length > 0 ? parseInt(a[0], 10, 600) : 30;
                PLAYERS.put(id, sec * 20);
                NEXT.put(id, tick + 100);
                title(TextFormatting.GOLD + "SINOVLAR BOSHLANDI!");
                msg("Har " + sec + " soniyada yangi hodisa. To'xtatish: /toxta");
            } else if (n.equals("toxta")) {
                PLAYERS.remove(id); NEXT.remove(id);
                TASKS.removeIf(t -> t.id.equals(id));
                msg("Sinovlar to'xtatildi.");
            } else {
                int i = a.length > 0 ? parseInt(a[0], 1, EVENTS.size()) - 1 : R.nextInt(EVENTS.size());
                fire(EVENTS.get(i));
            }
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        tick++;
        MinecraftServer sv = FMLCommonHandler.instance().getMinecraftServerInstance();
        Iterator<Tmp> it = TEMP.values().iterator();
        while (it.hasNext()) {
            Tmp t = it.next();
            if (tick >= t.until) { t.world.setBlockState(t.pos, t.old, 3); it.remove(); }
        }
        List<Task> now = TASKS;
        TASKS = new ArrayList<>();
        for (Task t : now) {
            if (tick < t.at) { TASKS.add(t); continue; }
            EntityPlayerMP pl = sv.getPlayerList().getPlayerByUUID(t.id);
            if (pl != null && pl.isEntityAlive()) { p = pl; w = pl.getServerWorld(); t.r.run(); }
        }
        for (Map.Entry<UUID, Integer> en : PLAYERS.entrySet()) {
            EntityPlayerMP pl = sv.getPlayerList().getPlayerByUUID(en.getKey());
            if (pl == null || !pl.isEntityAlive()) continue;
            p = pl; w = pl.getServerWorld();
            long left = NEXT.get(en.getKey()) - tick;
            if (left == 60 || left == 40 || left == 20)
                p.sendStatusMessage(new TextComponentString(TextFormatting.YELLOW + "Keyingi hodisa: " + left / 20), true);
            if (left <= 0) {
                NEXT.put(en.getKey(), tick + en.getValue());
                if (DECK.isEmpty()) {
                    List<Ev> all = new ArrayList<>(EVENTS);
                    Collections.shuffle(all);
                    DECK.addAll(all);
                }
                fire(DECK.pop());
            }
        }
    }

    static void fire(Ev ev) {
        String c = (ev.good ? TextFormatting.GREEN : TextFormatting.RED).toString();
        title(c + ev.name);
        msg(c + "[" + (EVENTS.indexOf(ev) + 1) + "] " + ev.name);
        ev.act.run();
    }

    // ---------- yordamchilar ----------
    static void msg(String s) { p.sendMessage(new TextComponentString(s)); }
    static void title(String s) { p.connection.sendPacket(new SPacketTitle(SPacketTitle.Type.TITLE, new TextComponentString(s))); }
    static void b(String n, Runnable r) { EVENTS.add(new Ev(n, false, r)); }
    static void g(String n, Runnable r) { EVENTS.add(new Ev(n, true, r)); }
    static void later(int delay, Runnable r) { Task t = new Task(); t.at = tick + delay; t.id = p.getUniqueID(); t.r = r; TASKS.add(t); }
    static void repeat(int times, int gap, Runnable r) { for (int i = 0; i < times; i++) later(i * gap + 1, r); }
    static void eff(Potion po, int sec, int lvl) { p.addPotionEffect(new PotionEffect(po, sec * 20, lvl)); }
    static void give(ItemStack s) { ItemHandlerHelper.giveItemToPlayer(p, s); }
    static void give(Item i, int n) { give(new ItemStack(i, n)); }
    static void give(Block bl, int n) { give(new ItemStack(bl, n)); }
    static void gift(Item i, Enchantment en, int lvl, String name) {
        ItemStack s = new ItemStack(i);
        s.addEnchantment(en, lvl);
        s.setStackDisplayName(name);
        give(s);
    }
    static int r(int n) { return R.nextInt(n * 2 + 1) - n; }
    static BlockPos near(int rad) {
        BlockPos o = p.getPosition().add(r(rad), 0, r(rad));
        for (int y = 5; y >= -8; y--)
            if (w.isAirBlock(o.up(y)) && !w.isAirBlock(o.up(y - 1))) return o.up(y);
        return o;
    }
    static void put(BlockPos pos, Block bl) { if (w.isAirBlock(pos)) w.setBlockState(pos, bl.getDefaultState(), 3); }
    static void tmp(BlockPos pos, Block bl, int sec, int flag) {
        if (w.getTileEntity(pos) != null || w.getBlockState(pos).getBlockHardness(w, pos) < 0) return;
        String key = w.provider.getDimension() + ":" + pos.toLong();
        Tmp t = TEMP.get(key);
        if (t == null) { t = new Tmp(); t.world = w; t.pos = pos; t.old = w.getBlockState(pos); TEMP.put(key, t); }
        t.until = tick + sec * 20;
        w.setBlockState(pos, bl.getDefaultState(), flag);
    }
    static void floor(Block bl, int rad, int sec) {
        BlockPos o = p.getPosition().down();
        for (int x = -rad; x <= rad; x++)
            for (int z = -rad; z <= rad; z++)
                if (!w.isAirBlock(o.add(x, 0, z))) tmp(o.add(x, 0, z), bl, sec, 2);
    }
    static void box(Block bl, int sec) {
        BlockPos o = p.getPosition();
        p.setPositionAndUpdate(o.getX() + 0.5, o.getY(), o.getZ() + 0.5);
        for (int x = -1; x <= 1; x++)
            for (int y = -1; y <= 2; y++)
                for (int z = -1; z <= 1; z++)
                    if ((x != 0 || z != 0 || y == -1 || y == 2) && w.isAirBlock(o.add(x, y, z))) tmp(o.add(x, y, z), bl, sec, 2);
    }
    static Entity spawn(String id, double x, double y, double z) {
        Entity e = EntityList.createEntityByIDFromName(new ResourceLocation(id), w);
        if (e == null) return null;
        e.setLocationAndAngles(x, y, z, R.nextFloat() * 360, 0);
        if (e instanceof EntityLiving) ((EntityLiving) e).onInitialSpawn(w.getDifficultyForLocation(new BlockPos(e)), null);
        w.spawnEntity(e);
        return e;
    }
    static void mob(String id, int n) {
        for (int i = 0; i < n; i++) { BlockPos s = near(7); spawn(id, s.getX() + 0.5, s.getY(), s.getZ() + 0.5); }
    }
    static void boss(String id, String name, int sec) {
        BlockPos s = near(6);
        Entity e = spawn(id, s.getX() + 0.5, s.getY(), s.getZ() + 0.5);
        if (e instanceof EntityLivingBase) {
            e.setCustomNameTag(name);
            e.setGlowing(true);
            EntityLivingBase l = (EntityLivingBase) e;
            l.addPotionEffect(new PotionEffect(MobEffects.STRENGTH, sec * 20, 1));
            l.addPotionEffect(new PotionEffect(MobEffects.RESISTANCE, sec * 20, 1));
        }
    }
    static void rain(ItemStack s, int n) {
        for (int i = 0; i < n; i++)
            w.spawnEntity(new EntityItem(w, p.posX + r(5), p.posY + 8 + R.nextInt(5), p.posZ + r(5), s.copy()));
    }
    static void weather(boolean rain, boolean thunder) {
        w.getWorldInfo().setCleanWeatherTime(rain ? 0 : 12000);
        w.getWorldInfo().setRaining(rain);
        w.getWorldInfo().setRainTime(6000);
        w.getWorldInfo().setThundering(thunder);
        w.getWorldInfo().setThunderTime(6000);
    }
    static void bolt(double x, double y, double z, boolean harmless) {
        w.addWeatherEffect(new net.minecraft.entity.effect.EntityLightningBolt(w, x, y, z, harmless));
    }
    static void tnt(double x, double y, double z, int fuse) {
        EntityTNTPrimed t = new EntityTNTPrimed(w, x, y, z, null);
        t.setFuse(fuse);
        w.spawnEntity(t);
    }
    static void sound(SoundEvent s) { w.playSound(null, p.posX, p.posY, p.posZ, s, SoundCategory.MASTER, 1F, 1F); }
    static void move(double x, double y, double z) { p.setPositionAndUpdate(x, y, z); p.fallDistance = 0; }
    static void launch(double v) { p.motionY = v; p.velocityChanged = true; }
    static int findTool(Class<? extends Item> type) {
        if (type.isInstance(p.getHeldItemMainhand().getItem())) return p.inventory.currentItem;
        for (int i = 0; i < p.inventory.getSizeInventory(); i++)
            if (type.isInstance(p.inventory.getStackInSlot(i).getItem())) return i;
        return -1;
    }
    static void breakHead(Class<? extends Item> type) {
        int i = findTool(type);
        if (i < 0) { msg("Sizda bunday asbob yo'q ekan, omadingiz bor!"); return; }
        msg(p.inventory.getStackInSlot(i).getDisplayName() + " uchi tushib ketdi, faqat tayoq qoldi!");
        p.inventory.setInventorySlotContents(i, new ItemStack(Items.STICK));
        sound(SoundEvents.ENTITY_ITEM_BREAK);
    }
    static void killMobs(int rad) {
        for (EntityLiving e : w.getEntitiesWithinAABB(EntityLiving.class, p.getEntityBoundingBox().grow(rad)))
            if (e instanceof IMob) e.setDead();
    }

    // ---------- YOMON HODISALAR ----------
    static void bad() {
        b("TSUNAMI! Balandga qoching!", () -> {
            BlockPos o = p.getPosition();
            sound(SoundEvents.ENTITY_ENDERDRAGON_GROWL);
            for (int i = 0; i < 12; i++) {
                int d = i;
                later(40 + i * 8, () -> {
                    for (int z = -8; z <= 8; z++)
                        for (int y = 0; y < 4; y++) {
                            BlockPos at = o.add(-12 + d * 2, y, z);
                            if (w.isAirBlock(at)) tmp(at, Blocks.FLOWING_WATER, 8, 3);
                        }
                });
            }
        });
        b("Bolta uchi tushib ketdi", () -> breakHead(ItemAxe.class));
        b("Qilich sinib qoldi", () -> breakHead(ItemSword.class));
        b("Cho'kich uchi tushib ketdi", () -> breakHead(ItemPickaxe.class));
        b("Belkurak uchi tushib ketdi", () -> breakHead(ItemSpade.class));
        b("Asboblar zanglab ketdi", () -> {
            for (ItemStack s : p.inventory.mainInventory)
                if (s.isItemStackDamageable()) s.setItemDamage(s.getMaxDamage() * 3 / 4);
        });
        b("Qo'lingizdagi narsa uchib ketdi", () -> {
            ItemStack s = p.getHeldItemMainhand();
            if (!s.isEmpty()) { p.dropItem(s.copy(), false); p.setHeldItem(EnumHand.MAIN_HAND, ItemStack.EMPTY); }
        });
        b("Sumka aralashib ketdi", () -> Collections.shuffle(p.inventory.mainInventory));
        b("Zirhlar yechilib ketdi", () -> {
            for (int i = 0; i < 4; i++) {
                ItemStack s = p.inventory.armorInventory.get(i);
                if (!s.isEmpty()) { p.inventory.armorInventory.set(i, ItemStack.EMPTY); give(s); }
            }
        });
        b("Boshingizga qovoq kiydirildi", () -> {
            ItemStack old = p.getItemStackFromSlot(EntityEquipmentSlot.HEAD);
            p.setItemStackToSlot(EntityEquipmentSlot.HEAD, new ItemStack(Blocks.PUMPKIN));
            if (!old.isEmpty()) give(old);
        });
        b("Qo'llar muzlab qoldi", () -> p.getCooldownTracker().setCooldown(p.getHeldItemMainhand().getItem(), 400));
        b("Zombi hujumi", () -> mob("zombie", 7));
        b("Skeletlar armiyasi", () -> mob("skeleton", 5));
        b("Kriperlar keldi", () -> mob("creeper", 3));
        b("O'rgimchaklar to'dasi", () -> mob("spider", 6));
        b("Zaharli g'or o'rgimchaklari", () -> mob("cave_spider", 4));
        b("Endermenlar g'azabda", () -> mob("enderman", 4));
        b("Jodugarlar yig'ini", () -> mob("witch", 2));
        b("Shilimshiqlar", () -> mob("slime", 6));
        b("Blaze hujumi", () -> mob("blaze", 3));
        b("Kumush qurtlar", () -> mob("silverfish", 10));
        b("Arvoh vekslar", () -> mob("vex", 4));
        b("Qaroqchilar", () -> mob("vindication_illager", 3));
        b("Sehrgar evoker", () -> mob("evocation_illager", 1));
        b("Osmonda gast", () -> spawn("ghast", p.posX, p.posY + 14, p.posZ));
        b("Magma kublari", () -> mob("magma_cube", 5));
        b("Cho'l zombilari", () -> mob("husk", 5));
        b("Muzli skeletlar", () -> mob("stray", 5));
        b("Cho'chqa-zombilar", () -> mob("zombie_pigman", 5));
        b("Qora skeletlar", () -> mob("wither_skeleton", 3));
        b("BOSS: Gigant zombi", () -> boss("giant", "Gigant", 120));
        b("BOSS: Zombi qirol", () -> boss("zombie", "Zombi qirol", 120));
        b("BOSS: Mergan", () -> boss("skeleton", "Mergan", 120));
        b("Chaqmoq urdi", () -> bolt(p.posX, p.posY, p.posZ, false));
        b("Momaqaldiroq bo'roni", () -> { weather(true, true); repeat(10, 20, () -> bolt(p.posX + r(8), p.posY, p.posZ + r(8), false)); });
        b("Meteor yomg'iri", () -> repeat(10, 12, () -> {
            Entity e = spawn("fireball", p.posX + r(10), p.posY + 25, p.posZ + r(10));
            if (e instanceof EntityFireball) ((EntityFireball) e).accelerationY = -0.1;
        }));
        b("O'q yomg'iri", () -> repeat(40, 3, () -> {
            Entity e = spawn("arrow", p.posX + r(5), p.posY + 12, p.posZ + r(5));
            if (e != null) e.motionY = -1.5;
        }));
        b("TNT yomg'iri", () -> repeat(6, 20, () -> tnt(p.posX + r(7), p.posY + 12, p.posZ + r(7), 60)));
        b("Ostingizda bomba! Qoching!", () -> { sound(SoundEvents.ENTITY_CREEPER_PRIMED); tnt(p.posX, p.posY, p.posZ, 70); });
        b("Zilzila", () -> { sound(SoundEvents.ENTITY_ENDERDRAGON_GROWL); eff(MobEffects.NAUSEA, 12, 0);
            repeat(20, 8, () -> { p.motionX = r(1) * 0.5; p.motionZ = r(1) * 0.5; launch(0.25); }); });
        b("Vulqon: yer lavaga aylanyapti!", () -> later(60, () -> floor(Blocks.LAVA, 3, 10)));
        b("Yer qizib ketdi", () -> floor(Blocks.MAGMA, 6, 20));
        b("Muzlik davri", () -> floor(Blocks.PACKED_ICE, 10, 30));
        b("Botqoqlik", () -> floor(Blocks.SOUL_SAND, 7, 30));
        b("Anvil yomg'iri", () -> repeat(12, 8, () -> put(p.getPosition().add(r(3), 10, r(3)), Blocks.ANVIL)));
        b("Qum ko'chkisi", () -> { BlockPos o = p.getPosition();
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) put(o.add(x, 8, z), Blocks.SAND); });
        b("Shag'al yomg'iri", () -> repeat(30, 4, () -> put(p.getPosition().add(r(4), 10, r(4)), Blocks.GRAVEL)));
        b("O'rgimchak to'ri", () -> { BlockPos o = p.getPosition();
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++)
                if (w.isAirBlock(o.add(x, 0, z))) tmp(o.add(x, 0, z), Blocks.WEB, 20, 2); });
        b("Obsidian qamoqxona", () -> box(Blocks.OBSIDIAN, 15));
        b("Shisha qafas", () -> box(Blocks.GLASS, 20));
        b("Yer yutdi", () -> { BlockPos o = p.getPosition().down();
            for (int y = 0; y < 6; y++) if (!w.isAirBlock(o.down(y))) tmp(o.down(y), Blocks.AIR, 15, 2); });
        b("Kosmosga uchdingiz", () -> { launch(2.5); later(20, () -> eff(MobEffects.RESISTANCE, 10, 2)); });
        b("Osmondan yiqilish (pastda suv yo'q!)", () -> { eff(MobEffects.RESISTANCE, 12, 3); move(p.posX, p.posY + 30, p.posZ); });
        b("Tasodifiy teleport", () -> { BlockPos s = near(40); move(s.getX() + 0.5, s.getY() + 1, s.getZ() + 0.5); });
        b("Bosh aylanishi", () -> repeat(8, 10, () -> p.connection.setPlayerLocation(p.posX, p.posY, p.posZ, R.nextFloat() * 360, r(30))));
        b("Yonib ketdingiz", () -> p.setFire(8));
        b("Ko'r bo'lib qoldingiz", () -> eff(MobEffects.BLINDNESS, 20, 0));
        b("Toshbaqa tezligi", () -> eff(MobEffects.SLOWNESS, 25, 2));
        b("Zaharlandingiz", () -> eff(MobEffects.POISON, 10, 1));
        b("Qurib qolish", () -> eff(MobEffects.WITHER, 8, 0));
        b("Holsizlik", () -> { eff(MobEffects.WEAKNESS, 40, 1); eff(MobEffects.MINING_FATIGUE, 40, 1); });
        b("Levitatsiya", () -> eff(MobEffects.LEVITATION, 6, 1));
        b("Qorin ochdi", () -> { p.getFoodStats().addStats(-10, 0F); eff(MobEffects.HUNGER, 20, 2); });
        b("Tajriba o'g'irlandi", () -> p.addExperienceLevel(-Math.min(5, p.experienceLevel)));
        b("Qorong'u tun", () -> { w.setWorldTime(18000); eff(MobEffects.BLINDNESS, 5, 0); mob("zombie", 3); });
    }

    // ---------- YAXSHI HODISALAR ----------
    static void good() {
        g("Olmos sovg'a", () -> give(Items.DIAMOND, 5));
        g("Oltin xazina", () -> give(Items.GOLD_INGOT, 16));
        g("Temir zaxirasi", () -> give(Items.IRON_INGOT, 24));
        g("Zumradlar", () -> give(Items.EMERALD, 12));
        g("Ko'mir qopi", () -> give(Items.COAL, 32));
        g("Olmos yomg'iri", () -> rain(new ItemStack(Items.DIAMOND), 10));
        g("Oltin olma yomg'iri", () -> rain(new ItemStack(Items.GOLDEN_APPLE), 5));
        g("Go'sht yomg'iri", () -> rain(new ItemStack(Items.COOKED_BEEF), 20));
        g("Tort bayrami", () -> { give(Items.CAKE, 1); give(Items.COOKIE, 16); });
        g("Dehqon sovg'asi", () -> { give(Items.BREAD, 16); give(Items.APPLE, 16); give(Items.MELON, 16); });
        g("Yog'och ombori", () -> give(Blocks.LOG, 48));
        g("Qurilish materiallari", () -> { give(Blocks.COBBLESTONE, 64); give(Blocks.GLASS, 32); give(Blocks.TORCH, 32); });
        g("Olmos bloki", () -> give(Blocks.DIAMOND_BLOCK, 1));
        g("Ender sandiq", () -> { give(Blocks.ENDER_CHEST, 1); give(Blocks.OBSIDIAN, 8); });
        g("Ender marvaridlar", () -> give(Items.ENDER_PEARL, 8));
        g("Kamon va o'qlar", () -> { give(Items.BOW, 1); give(Items.ARROW, 64); });
        g("Afsonaviy qilich", () -> gift(Items.DIAMOND_SWORD, Enchantments.SHARPNESS, 5, "Chaqmoq tig'i"));
        g("Super cho'kich", () -> gift(Items.DIAMOND_PICKAXE, Enchantments.FORTUNE, 3, "Boylik cho'kichi"));
        g("Super bolta", () -> gift(Items.DIAMOND_AXE, Enchantments.EFFICIENCY, 5, "O'rmon boltasi"));
        g("Uchqur belkurak", () -> gift(Items.DIAMOND_SHOVEL, Enchantments.EFFICIENCY, 5, "Tez belkurak"));
        g("Olov qilichi", () -> gift(Items.IRON_SWORD, Enchantments.FIRE_ASPECT, 2, "Olov qilichi"));
        g("Itaruvchi tayoq", () -> gift(Items.STICK, Enchantments.KNOCKBACK, 10, "Sehrli tayoq"));
        g("Olmos dubulg'a", () -> gift(Items.DIAMOND_HELMET, Enchantments.PROTECTION, 4, "Qahramon dubulg'asi"));
        g("Olmos ko'krak zirhi", () -> gift(Items.DIAMOND_CHESTPLATE, Enchantments.PROTECTION, 4, "Qahramon zirhi"));
        g("Olmos shim", () -> gift(Items.DIAMOND_LEGGINGS, Enchantments.PROTECTION, 4, "Qahramon shimi"));
        g("Sakrovchi etik", () -> gift(Items.DIAMOND_BOOTS, Enchantments.FEATHER_FALLING, 4, "Yumshoq etik"));
        g("Elitra qanotlari", () -> { give(Items.ELYTRA, 1); give(Items.FIREWORKS, 32); });
        g("Ikkinchi jon totemi", () -> give(Items.TOTEM_OF_UNDYING, 1));
        g("Asboblar ta'mirlandi", () -> {
            for (ItemStack s : p.inventory.mainInventory) if (s.isItemStackDamageable()) s.setItemDamage(0);
            for (ItemStack s : p.inventory.armorInventory) if (s.isItemStackDamageable()) s.setItemDamage(0);
        });
        g("Qo'ldagi narsa ikki barobar", () -> { ItemStack s = p.getHeldItemMainhand();
            if (!s.isEmpty() && s.getMaxStackSize() > 1) give(s.copy()); else give(Items.DIAMOND, 2); });
        g("To'liq davolanish", () -> { p.heal(100); p.getFoodStats().addStats(20, 1F); p.extinguish(); });
        g("Yomon effektlar tozalandi", () -> { p.clearActivePotions(); p.extinguish(); });
        g("Qo'shimcha yuraklar", () -> { eff(MobEffects.HEALTH_BOOST, 120, 4); p.heal(20); });
        g("Oltin himoya", () -> eff(MobEffects.ABSORPTION, 90, 3));
        g("Regeneratsiya", () -> eff(MobEffects.REGENERATION, 30, 1));
        g("Super tezlik", () -> eff(MobEffects.SPEED, 45, 3));
        g("Super sakrash", () -> eff(MobEffects.JUMP_BOOST, 40, 3));
        g("Super kuch", () -> eff(MobEffects.STRENGTH, 45, 2));
        g("Temir tana", () -> eff(MobEffects.RESISTANCE, 45, 2));
        g("Olovdan himoya", () -> eff(MobEffects.FIRE_RESISTANCE, 120, 0));
        g("Suv ostida nafas", () -> eff(MobEffects.WATER_BREATHING, 120, 0));
        g("Tunda ko'rish", () -> eff(MobEffects.NIGHT_VISION, 120, 0));
        g("Ko'rinmas odam", () -> eff(MobEffects.INVISIBILITY, 45, 0));
        g("Tez qazish", () -> eff(MobEffects.HASTE, 60, 2));
        g("To'qlik", () -> eff(MobEffects.SATURATION, 10, 1));
        g("Tajriba +10", () -> p.addExperienceLevel(10));
        g("Tajriba sharlari", () -> repeat(30, 3, () -> w.spawnEntity(new EntityXPOrb(w, p.posX + r(3), p.posY + 6, p.posZ + r(3), 10))));
        g("Sehrli shishalar", () -> give(Items.EXPERIENCE_BOTTLE, 24));
        g("Temir golem qo'riqchi", () -> mob("villager_golem", 2));
        g("Bo'rilar do'stlaringiz", () -> { for (int i = 0; i < 4; i++) {
            Entity e = spawn("wolf", p.posX, p.posY, p.posZ);
            if (e instanceof net.minecraft.entity.passive.EntityWolf) {
                net.minecraft.entity.passive.EntityWolf wolf = (net.minecraft.entity.passive.EntityWolf) e;
                wolf.setTamed(true); wolf.setOwnerId(p.getUniqueID()); wolf.setHealth(20F); } } });
        g("Ot keldi (egar bilan)", () -> { mob("horse", 1); give(Items.SADDLE, 1); });
        g("Ferma hayvonlari", () -> { mob("cow", 3); mob("sheep", 3); mob("pig", 3); mob("chicken", 3); });
        g("Quyonlar", () -> mob("rabbit", 8));
        g("To'tiqushlar", () -> mob("parrot", 4));
        g("Qishloqliklar mehmonga", () -> mob("villager", 3));
        g("Qo'ziqorin sigir", () -> mob("mooshroom", 2));
        g("Yovuz moblar yo'qoldi", () -> killMobs(40));
        g("Quyoshli kun", () -> { w.setWorldTime(1000); weather(false, false); });
        g("Salyut!", () -> repeat(15, 6, () -> w.spawnEntity(new EntityFireworkRocket(w, p.posX + r(6), p.posY + 1, p.posZ + r(6), new ItemStack(Items.FIREWORKS)))));
        g("Gullar bog'i", () -> { for (int i = 0; i < 40; i++) put(near(7), i % 2 == 0 ? Blocks.RED_FLOWER : Blocks.YELLOW_FLOWER); });
        g("Ustaxona", () -> { put(near(3), Blocks.CRAFTING_TABLE); put(near(3), Blocks.FURNACE); give(Items.COAL, 16); });
        g("Xazina uyumi", () -> { for (int i = 0; i < 3; i++) { put(near(5), Blocks.GOLD_BLOCK); put(near(5), Blocks.IRON_BLOCK); } put(near(5), Blocks.EMERALD_BLOCK); });
        g("JACKPOT!", () -> { sound(SoundEvents.ENTITY_PLAYER_LEVELUP); give(Items.DIAMOND, 16); give(Items.GOLDEN_APPLE, 8); give(Items.TOTEM_OF_UNDYING, 1); p.addExperienceLevel(15); });
    }
}
