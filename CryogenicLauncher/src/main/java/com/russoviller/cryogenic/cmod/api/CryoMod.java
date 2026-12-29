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

/**
 * Ponto de entrada de um mod do Launcher (.cmod).
 * <p>
 * A classe indicada em "main" no cmod.json precisa implementar esta interface e ter um construtor
 * público sem parâmetros. O Launcher chama {@link #onEnable} quando o mod é ativado (ou quando o
 * Launcher abre com ele ativo) e {@link #onDisable} quando ele é desativado ou apagado.
 * <p>
 * Tudo é chamado na thread principal (da tela). Trabalho pesado: use
 * {@link CryoModApi#runInBackground(Runnable)}.
 */
public interface CryoMod {

    /** O mod foi ativado: registre aqui os seus botões ({@link CryoModApi#addButton}). */
    void onEnable(CryoModApi api) throws Exception;

    /** O mod foi desativado/apagado: pare o que estiver rodando. Os botões são removidos sozinhos. */
    default void onDisable() {
    }
}
