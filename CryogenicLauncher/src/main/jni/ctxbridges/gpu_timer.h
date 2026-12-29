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

#ifndef CRYO_GPU_TIMER_H
#define CRYO_GPU_TIMER_H

/** em volta do eglSwapBuffers, na thread que desenha */
void cryo_gpu_timer_frame_end(void);
void cryo_gpu_timer_frame_begin(void);
/** o mesmo para o Mesa sem janela (Zink, Turnip, Freedreno, Panfrost) */
void cryo_gpu_timer_osm_frame_end(void* context);
void cryo_gpu_timer_osm_frame_begin(void* context);

/** Minecraft 26.3+ (SDL): o EGL que o SDL abriu, para os renderizadores que não usam o driver do celular */
void cryo_gpu_timer_use_egl(void* (*get_current_context)(void), void* (*get_proc_address)(const char*));

#endif
