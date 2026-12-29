/*
 * Cryogenic Launcher
 * Copyright (C) 2026 RussoViller
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3 of the License.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 *
 * Additional terms under Section 7 of the License: see RVCLapk1.2.md, Section 3.
 */

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Põe o CryoGpuTimer dentro do lwjgl-vulkan.jar e faz os métodos de envio e de apresentação chamarem ele.
 * Uso: ver patch.sh. Rodar de novo num jar já modificado só troca a classe do medidor.
 */
public class PatchVulkan {
    private static final String TIMER = "org/lwjgl/vulkan/CryoGpuTimer";
    private static final Set<String> done = new HashSet<>();

    public static void main(String[] args) throws Exception {
        Path jar = Paths.get(args[0]), classes = Paths.get(args[1]);
        Path out = Files.createTempFile(jar.toAbsolutePath().getParent(), "vk", ".jar");
        try (ZipFile in = new ZipFile(jar.toFile()); ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(out))) {
            zip.setLevel(9);
            long time = in.getEntry("org/lwjgl/vulkan/VK.class").getTime();
            for (Enumeration<? extends ZipEntry> e = in.entries(); e.hasMoreElements(); ) {
                ZipEntry entry = e.nextElement();
                if (entry.getName().startsWith(TIMER)) continue;
                byte[] data = read(in.getInputStream(entry));
                switch (entry.getName()) {
                    case "org/lwjgl/vulkan/VK10.class": data = patch(data, "nvkQueueSubmit", false); break;
                    case "org/lwjgl/vulkan/VK13.class": data = patch(data, "nvkQueueSubmit2", false); break;
                    case "org/lwjgl/vulkan/KHRSynchronization2.class": data = patch(data, "nvkQueueSubmit2KHR", false); break;
                    case "org/lwjgl/vulkan/KHRSwapchain.class": data = patch(data, "nvkQueuePresentKHR", true); break;
                    default: break;
                }
                put(zip, entry.getName(), entry.getTime(), data);
            }
            for (String name : new String[]{"CryoGpuTimer", "CryoGpuTimer$Meter"})
                put(zip, "org/lwjgl/vulkan/" + name + ".class", time, Files.readAllBytes(classes.resolve("org/lwjgl/vulkan/" + name + ".class")));
        }
        if (done.size() != 4) { Files.delete(out); throw new IllegalStateException("only patched " + done); }
        Files.move(out, jar, StandardCopyOption.REPLACE_EXISTING);
        System.out.println(jar + ": " + done);
    }

    private static byte[] patch(byte[] data, String method, boolean present) {
        ClassReader reader = new ClassReader(data);
        boolean[] already = {false}, counts = {false};
        reader.accept(new ClassVisitor(Opcodes.ASM5) {
            @Override public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                return new MethodVisitor(Opcodes.ASM5) {
                    @Override public void visitMethodInsn(int op, String owner, String n, String d, boolean itf) {
                        if (owner.equals(TIMER)) already[0] = true;
                        if (n.equals("updateFps")) counts[0] = true;
                    }
                };
            }
        }, 0);
        done.add(method);
        if (already[0]) return data;
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        boolean[] found = {false};
        reader.accept(new ClassVisitor(Opcodes.ASM5, writer) {
            @Override public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                MethodVisitor to = super.visitMethod(access, name, desc, sig, ex);
                if (!name.equals(method) || !desc.startsWith("(Lorg/lwjgl/vulkan/VkQueue;")) return to;
                found[0] = true;
                return new MethodVisitor(Opcodes.ASM5, to) {
                    @Override public void visitCode() {
                        super.visitCode();
                        super.visitVarInsn(Opcodes.ALOAD, 0);
                        if (present) super.visitInsn(counts[0] ? Opcodes.ICONST_0 : Opcodes.ICONST_1);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, TIMER, present ? "present" : "submit", present ? "(Lorg/lwjgl/vulkan/VkQueue;Z)V" : "(Lorg/lwjgl/vulkan/VkQueue;)V", false);
                    }
                };
            }
        }, 0);
        if (!found[0]) throw new IllegalStateException(method + " not found");
        return writer.toByteArray();
    }

    private static void put(ZipOutputStream zip, String name, long time, byte[] data) throws Exception {
        ZipEntry e = new ZipEntry(name); e.setTime(time);
        zip.putNextEntry(e); zip.write(data); zip.closeEntry();
    }

    private static byte[] read(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream(); byte[] b = new byte[8192];
        for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
        in.close();
        return out.toByteArray();
    }
}
