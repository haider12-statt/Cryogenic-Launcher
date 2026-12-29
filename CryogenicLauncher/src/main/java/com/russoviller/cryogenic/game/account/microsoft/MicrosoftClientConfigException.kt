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

package com.russoviller.cryogenic.game.account.microsoft

import com.russoviller.cryogenic.R

class MicrosoftClientConfigException(val reason: Reason) : RuntimeException(reason.name) {
    enum class Reason(val messageRes: Int) {
        MISSING_CLIENT_ID(R.string.cryo_ms_error_missing_client_id),
        APP_NOT_FOUND(R.string.cryo_ms_error_app_not_found),
        PUBLIC_FLOW_DISABLED(R.string.cryo_ms_error_public_flow_disabled),
        APP_NOT_APPROVED(R.string.cryo_ms_error_app_not_approved)
    }
}
