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

package com.russoviller.cryogenic.cmod.api;

import android.graphics.Bitmap;

/**
 * Botão de um mod na tela CryoMods. Ao tocar, o Launcher abre uma área para o mod
 * ({@link CryoModScreen}) e chama {@link Action#onClick}.
 */
public final class CryoModButton {

    /** O que acontece ao tocar no botão. */
    public interface Action {
        void onClick(CryoModScreen screen) throws Exception;
    }

    private final String id;
    private final String title;
    private final String description;
    private final Bitmap icon;
    private final Action action;

    /**
     * @param id          identificador do botão (único dentro do mod)
     * @param title       nome do botão
     * @param description texto curto embaixo do nome (pode ser null)
     * @param icon        ícone (pode ser null: usa o ícone do mod)
     * @param action      o que fazer ao tocar
     */
    public CryoModButton(String id, String title, String description, Bitmap icon, Action action) {
        if (id == null || id.isEmpty()) throw new IllegalArgumentException("id");
        if (action == null) throw new IllegalArgumentException("action");
        this.id = id;
        this.title = title == null ? id : title;
        this.description = description;
        this.icon = icon;
        this.action = action;
    }

    public String getId() { return id; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public Bitmap getIcon() { return icon; }
    public Action getAction() { return action; }
}
