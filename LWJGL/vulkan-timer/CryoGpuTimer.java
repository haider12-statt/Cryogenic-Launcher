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

package org.lwjgl.vulkan;

import java.nio.LongBuffer;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingQueue;

import org.lwjgl.system.MemoryStack;

/**
 * Cryogenic: uso da GPU quando o jogo desenha por Vulkan (o OpenGL é medido em gpu_timer.c, no launcher).
 *
 * No fim de cada quadro uma cerca (VkFence) vai para a fila sem nenhum trabalho junto: ela abre quando a GPU termina tudo o que
 * foi enviado antes. O quadro ocupou a GPU do primeiro envio dele (ou do fim do quadro anterior, o que vier depois) até a cerca
 * abrir, e a soma do último segundo é a porcentagem. Só roda enquanto o medidor está na tela.
 *
 * Os métodos de envio e de apresentação do LWJGL chamam esta classe (ver PatchVulkan).
 */
public final class CryoGpuTimer {
    private static final int SLOTS = 8;
    private static final long WINDOW_NS = 1_000_000_000L;

    private static volatile boolean off, active;
    private static volatile long queue, firstSubmit;
    private static Meter meter;

    private CryoGpuTimer() {}

    /** o medidor está na tela? */
    private static native boolean wanted();
    /** 0..100; -2 = não dá para medir */
    private static native void report(int percent);
    /** conta um quadro (o LWJGL 3.4.1 do launcher já conta sozinho) */
    private static native void frame();

    /** alguma coisa foi enviada para a fila */
    public static void submit(VkQueue to) {
        if (active && firstSubmit == 0L && to.address() == queue) firstSubmit = System.nanoTime();
    }

    /** o quadro acabou e vai para a tela (na thread que é dona da fila) */
    public static void present(VkQueue from, boolean count) {
        if (off) return;
        try {
            if (count) frame();
            if (!wanted()) { active = false; return; }
            long start = firstSubmit;
            if (meter == null || meter.device != from.getDevice()) { meter = new Meter(from.getDevice()); active = false; }
            if (active && from.address() == queue) meter.end(from, start);
            else { meter.restart = true; queue = from.address(); active = true; }
            firstSubmit = 0L;
        } catch (Throwable t) {
            giveUp(t);
        }
    }

    private static void giveUp(Throwable why) {
        off = true; active = false;
        System.out.println("CryoGpuTimer: GPU usage is off for this game: " + why);
        try { report(-2); } catch (Throwable ignored) {}
    }

    private static final class Meter extends Thread {
        final VkDevice device;
        volatile boolean restart = true;
        private final ConcurrentLinkedQueue<Long> free = new ConcurrentLinkedQueue<>();
        private final LinkedBlockingQueue<long[]> sent = new LinkedBlockingQueue<>();

        Meter(VkDevice device) {
            super("Cryo-GpuTimer");
            this.device = device;
            try (MemoryStack stack = MemoryStack.stackPush()) {
                VkFenceCreateInfo info = VkFenceCreateInfo.calloc(stack).sType(VK10.VK_STRUCTURE_TYPE_FENCE_CREATE_INFO);
                LongBuffer one = stack.mallocLong(1);
                for (int i = 0; i < SLOTS; i++) {
                    int r = VK10.vkCreateFence(device, info, null, one);
                    if (r != VK10.VK_SUCCESS) throw new IllegalStateException("vkCreateFence " + r);
                    free.add(one.get(0));
                }
            }
            setDaemon(true);
            setPriority(MAX_PRIORITY);
            start();
        }

        void end(VkQueue queue, long start) {
            Long fence = free.poll();
            if (fence == null) return;
            int r = VK10.nvkQueueSubmit(queue, 0, 0L, fence);
            if (r != VK10.VK_SUCCESS) throw new IllegalStateException("vkQueueSubmit " + r);
            sent.add(new long[]{fence, start});
        }

        @Override
        public void run() {
            long last = 0L, busy = 0L, since = 0L;
            try {
                while (true) {
                    long[] one = sent.take();
                    int r = VK10.vkWaitForFences(device, one[0], true, 5_000_000_000L);
                    //a GPU travou ou o jogo está fechando: esta cerca não volta mais para a roda
                    if (r == VK10.VK_TIMEOUT) { last = 0L; continue; }
                    if (r != VK10.VK_SUCCESS) throw new IllegalStateException("vkWaitForFences " + r);
                    long now = System.nanoTime();
                    VK10.vkResetFences(device, one[0]);
                    free.add(one[0]);
                    if (restart) { restart = false; last = 0L; }
                    if (last == 0L) { last = since = now; busy = 0L; continue; }
                    if (one[1] != 0L) busy += Math.max(0L, now - Math.max(one[1], last));
                    last = now;
                    long wall = now - since;
                    if (wall < WINDOW_NS) continue;
                    report((int) Math.min(100L, busy * 100L / wall));
                    since = now; busy = 0L;
                }
            } catch (InterruptedException e) {
                //acabou
            } catch (Throwable t) {
                giveUp(t);
            }
        }
    }
}
