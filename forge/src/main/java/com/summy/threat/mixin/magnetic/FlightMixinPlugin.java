package com.summy.threat.mixin.magnetic;

import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Set;

/** 只对已核对的弹道结构注入。缺模组、方法改名或扫段入口变化均交还原模组。 */
public final class FlightMixinPlugin implements IMixinConfigPlugin {
    @Override public boolean shouldApplyMixin(String target, String mixin) {
        String mod = target.startsWith("com.tacz.") ? "tacz" : target.startsWith("io.redspace.")
                ? "irons_spellbooks" : "immersiveengineering";
        var mods = LoadingModList.get();
        var file = mods == null ? null : mods.getModFileById(mod);
        if (file == null) return false;
        String owner = target.replace('.', '/');
        ClassNode node = new ClassNode();
        try (var stream = Files.newInputStream(file.getFile().findResource(owner + ".class"))) {
            new ClassReader(stream).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        } catch (IOException | IllegalArgumentException absent) { return false; }
        return switch (mod) {
            case "tacz" -> target.endsWith("EntityUtil")
                    ? calls(node, "findEntityOnPath", "m_19749_") == 1 && calls(node, "findEntitiesOnPath", "m_19749_") == 1
                    : calls(node, "onBulletTick", "m_20182_") == 2 && calls(node, "m_8119_", "friction") == 1
                    && calls(node, "onBulletTick", "onHitEntity") == 1;
            case "irons_spellbooks" -> calls(node, "travel", "m_82549_") == 1
                    && calls(node, "m_8119_", "handleHitDetection") == 1;
            default -> calls(node, "m_8119_", "m_82549_") == 1 && calls(node, "m_8119_", "m_82490_") == 1;
        };
    }

    private static int calls(ClassNode node, String method, String name) {
        int count = 0;
        for (var m : node.methods) {
            if (!m.name.equals(method)) continue;
            for (var insn : m.instructions) {
                if (insn instanceof MethodInsnNode call && call.name.equals(name)
                        || insn instanceof FieldInsnNode field && field.name.equals(name)) count++;
            }
        }
        return count;
    }

    @Override public void onLoad(String pkg) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> mine, Set<String> others) {}
    @Override public List<String> getMixins() { return List.of(); }
    @Override public void preApply(String name, ClassNode type, String mixin, IMixinInfo info) {}
    @Override public void postApply(String name, ClassNode type, String mixin, IMixinInfo info) {}
}
