package dev.mintpvp.practice;

import com.destroystokyo.paper.profile.ProfileProperty;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/** real server-side fake players, reached by reflection */
public final class NmsBots {

    private static boolean ready;
    private static String problem = "not initialised";

    private static Method serverOf, levelOf, snapTo, addNewPlayer, removePlayer, tick, doTick, bukkit, handleOf, send, flowValue;
    private static Constructor<?> playerCtor, connCtor, channelCtor, listenerCtor, profileCtor, propertyCtor, propertyMapCtor, infoCtor, entryCtor, removeInfoCtor, clientInfoCtor;
    private static Method defaultCookie;
    private static Object serverbound, removalDiscarded, survival;
    private static Class<?> cAction, cHandler;
    private static Field connectionField;

    private interface Field { Object get(Object o) throws Exception; }

    private NmsBots() {}

    public static boolean available() {
        if (!ready && "not initialised".equals(problem)) init();
        return ready;
    }

    public static String problem() {
        return problem;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static synchronized void init() {
        try {
            Class<?> cServer = Class.forName("net.minecraft.server.MinecraftServer");
            Class<?> cLevel = Class.forName("net.minecraft.server.level.ServerLevel");
            Class<?> cPlayer = Class.forName("net.minecraft.server.level.ServerPlayer");
            Class<?> cInfo = Class.forName("net.minecraft.server.level.ClientInformation");
            Class<?> cProfile = Class.forName("com.mojang.authlib.GameProfile");
            Class<?> cProperty = Class.forName("com.mojang.authlib.properties.Property");
            Class<?> cPropertyMap = Class.forName("com.mojang.authlib.properties.PropertyMap");
            Class<?> cMulti = Class.forName("com.google.common.collect.Multimap");
            Class<?> cConn = Class.forName("net.minecraft.network.Connection");
            Class<?> cFlow = Class.forName("net.minecraft.network.protocol.PacketFlow");
            Class<?> cCookie = Class.forName("net.minecraft.server.network.CommonListenerCookie");
            Class<?> cListener = Class.forName("net.minecraft.server.network.ServerGamePacketListenerImpl");
            Class<?> cChannel = Class.forName("io.netty.channel.embedded.EmbeddedChannel");
            cHandler = Class.forName("io.netty.channel.ChannelHandler");
            Class<?> cEntity = Class.forName("net.minecraft.world.entity.Entity");
            Class<?> cRemoval = Class.forName("net.minecraft.world.entity.Entity$RemovalReason");
            Class<?> cInfoPacket = Class.forName("net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket");
            cAction = Class.forName("net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket$Action");
            Class<?> cEntry = Class.forName("net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket$Entry");
            Class<?> cRemoveInfo = Class.forName("net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket");
            Class<?> cGameType = Class.forName("net.minecraft.world.level.GameType");
            Class<?> cComponent = Class.forName("net.minecraft.network.chat.Component");
            Class<?> cChatData = Class.forName("net.minecraft.network.chat.RemoteChatSession$Data");
            Class<?> cCraftPlayer = Class.forName("org.bukkit.craftbukkit.entity.CraftPlayer");
            Class<?> cPacket = Class.forName("net.minecraft.network.protocol.Packet");
            Class<?> cCommon = Class.forName("net.minecraft.server.network.ServerCommonPacketListenerImpl");

            serverOf = Bukkit.getServer().getClass().getMethod("getServer");
            levelOf = Class.forName("org.bukkit.craftbukkit.CraftWorld").getMethod("getHandle");
            playerCtor = cPlayer.getConstructor(cServer, cLevel, cProfile, cInfo);
            connCtor = cConn.getConstructor(cFlow);
            channelCtor = cChannel.getConstructor(Array.newInstance(cHandler, 0).getClass());
            defaultCookie = cCookie.getMethod("createInitial", cProfile, boolean.class);
            listenerCtor = cListener.getConstructor(cServer, cConn, cPlayer, cCookie);
            profileCtor = cProfile.getConstructor(UUID.class, String.class, cPropertyMap);
            propertyCtor = cProperty.getConstructor(String.class, String.class, String.class);
            propertyMapCtor = cPropertyMap.getConstructor(cMulti);
            snapTo = cEntity.getMethod("snapTo", double.class, double.class, double.class, float.class, float.class);
            addNewPlayer = cLevel.getMethod("addNewPlayer", cPlayer);
            removePlayer = cLevel.getMethod("removePlayerImmediately", cPlayer, cRemoval);
            tick = cPlayer.getMethod("tick");
            doTick = cPlayer.getMethod("doTick");
            bukkit = cPlayer.getMethod("getBukkitEntity");
            handleOf = cCraftPlayer.getMethod("getHandle");
            send = cCommon.getMethod("send", cPacket);
            infoCtor = cInfoPacket.getConstructor(EnumSet.class, List.class);
            entryCtor = cEntry.getConstructor(UUID.class, cProfile, boolean.class, int.class, cGameType, cComponent, boolean.class, int.class, cChatData);
            removeInfoCtor = cRemoveInfo.getConstructor(List.class);
            Class<?> cVis = Class.forName("net.minecraft.world.entity.player.ChatVisiblity");
            Class<?> cArm = Class.forName("net.minecraft.world.entity.HumanoidArm");
            Class<?> cParticles = Class.forName("net.minecraft.server.level.ParticleStatus");
            clientInfoCtor = cInfo.getConstructor(String.class, int.class, cVis, boolean.class, int.class, cArm, boolean.class, boolean.class, cParticles);
            serverbound = Enum.valueOf((Class) cFlow, "SERVERBOUND");
            removalDiscarded = Enum.valueOf((Class) cRemoval, "DISCARDED");
            survival = Enum.valueOf((Class) cGameType, "SURVIVAL");
            var field = cPlayer.getField("connection");
            connectionField = field::get;
            ready = true;
            problem = null;
        } catch (Throwable t) {
            ready = false;
            problem = t.toString();
        }
    }

    /** make a fake player and put it in the world; returns the server-side handle */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object create(World world, Location at, String name, Collection<ProfileProperty> skin) throws Exception {
        if (!available()) throw new IllegalStateException(problem);
        Object server = serverOf.invoke(Bukkit.getServer());
        Object level = levelOf.invoke(world);
        var map = com.google.common.collect.LinkedHashMultimap.create();
        for (ProfileProperty p : skin) map.put(p.getName(), propertyCtor.newInstance(p.getName(), p.getValue(), p.getSignature()));
        Object profile = profileCtor.newInstance(UUID.randomUUID(), name, propertyMapCtor.newInstance(map));
        Object vis = Enum.valueOf((Class) clientInfoCtor.getParameterTypes()[2], "FULL");
        Object arm = Enum.valueOf((Class) clientInfoCtor.getParameterTypes()[5], "RIGHT");
        Object particles = Enum.valueOf((Class) clientInfoCtor.getParameterTypes()[8], "ALL");
        Object info = clientInfoCtor.newInstance("en_us", 2, vis, true, 127, arm, false, true, particles);
        Object handle = playerCtor.newInstance(server, level, profile, info);
        Object conn = connCtor.newInstance(serverbound);
        Object handlers = Array.newInstance(cHandler, 1);
        Array.set(handlers, 0, conn);
        channelCtor.newInstance(handlers);
        Object cookie = defaultCookie.invoke(null, profile, false);
        listenerCtor.newInstance(server, conn, handle, cookie);
        snapTo.invoke(handle, at.getX(), at.getY(), at.getZ(), at.getYaw(), at.getPitch());
        addNewPlayer.invoke(level, handle);
        return handle;
    }

    public static Player bukkit(Object handle) throws Exception {
        return (Player) bukkit.invoke(handle);
    }

    /** one server tick of the fake player */
    public static void tick(Object handle) throws Exception {
        tick.invoke(handle);
        doTick.invoke(handle);
    }

    public static void remove(World world, Object handle) throws Exception {
        removePlayer.invoke(levelOf.invoke(world), handle, removalDiscarded);
    }

    /** tell a client about the fake player so it can draw the skin (kept out of the tab list) */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void showTo(Player viewer, Object handle, Object profile) {
        try {
            if (!handleOf.getDeclaringClass().isInstance(viewer)) return;
            Object entry = entryCtor.newInstance(bukkit(handle).getUniqueId(), profile, false, 0, survival, null, true, 0, null);
            EnumSet actions = EnumSet.of(Enum.valueOf((Class) cAction, "ADD_PLAYER"), Enum.valueOf((Class) cAction, "UPDATE_LISTED"));
            sendTo(viewer, infoCtor.newInstance(actions, List.of(entry)));
        } catch (Throwable t) {
            problem = t.toString();
        }
    }

    public static void hideFrom(Player viewer, UUID id) {
        try {
            if (!handleOf.getDeclaringClass().isInstance(viewer)) return;
            sendTo(viewer, removeInfoCtor.newInstance(new ArrayList<>(List.of(id))));
        } catch (Throwable t) {
            problem = t.toString();
        }
    }

    private static void sendTo(Player viewer, Object packet) throws Exception {
        Object nms = handleOf.invoke(viewer);
        Object conn = connectionField.get(nms);
        if (conn != null) send.invoke(conn, packet);
    }

    /** the authlib profile the fake player was built with */
    public static Object profileOf(Object handle) throws Exception {
        return handle.getClass().getMethod("getGameProfile").invoke(handle);
    }
}
