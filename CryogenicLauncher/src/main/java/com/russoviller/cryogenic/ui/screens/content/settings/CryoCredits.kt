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

package com.russoviller.cryogenic.ui.screens.content.settings

import com.russoviller.cryogenic.ui.components.cryoBackground

import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.cryoGradient

internal class CreditEntry(
    val name: String,
    @param:StringRes val roleRes: Int,
    val url: String
)

/** Os projetos que aparecem no menu de créditos da aba Sobre ([AboutMenu.CREDITS]). */
internal val credits = listOf(
    CreditEntry("Zalith Launcher 2", R.string.cryo_credit_zl2, "https://github.com/ZalithLauncher/ZalithLauncher2"),
    CreditEntry("PojavLauncher", R.string.cryo_credit_pojav, "https://github.com/PojavLauncherTeam/PojavLauncher"),
    CreditEntry("Fold Craft Launcher (FCL)", R.string.cryo_credit_fcl, "https://github.com/FCL-Team/FoldCraftLauncher"),
    CreditEntry("HMCL", R.string.cryo_credit_hmcl, "https://github.com/HMCL-dev/HMCL"),
    CreditEntry("PCL2", R.string.cryo_credit_pcl, "https://github.com/Meloong-Git/PCL"),
    CreditEntry("Zalith Launcher 2 Plus", R.string.cryo_credit_zl2plus, "https://github.com/Star1xr/ZalithLauncher2Plus"),
    CreditEntry("MinecraftCapes", R.string.cryo_credit_minecraftcapes, "https://minecraftcapes.net"),
    CreditEntry("Ely.by", R.string.cryo_credit_elyby, "https://ely.by"),
    CreditEntry("Aerix Launcher", R.string.cryo_credit_aerix, "https://github.com/entitybrian69-bit/Aerix-launcher"),
    CreditEntry("antisocialcord-kt", R.string.cryo_credit_antisocialcord, "https://github.com/Nightdavisao/antisocialcord-kt"),
    CreditEntry("Modrinth", R.string.cryo_credit_modrinth, "https://github.com/modrinth/code"),
    CreditEntry("BMCLAPI", R.string.cryo_credit_bmclapi, "https://bmclapidoc.bangbang93.com"),
    CreditEntry("MCIM", R.string.cryo_credit_mcim, "https://github.com/mcmod-info-mirror/mcim")
)

@Composable
internal fun CreditTile(entry: CreditEntry) {
    Row(
        modifier = Modifier.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .cryoBackground(cryoGradient()),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = entry.name.take(1),
                style = MaterialTheme.typography.titleMedium.copy(shadow = null),
                fontWeight = FontWeight.Black,
                color = CryoGlassColors.Deep
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Black,
                color = Color.White,
                maxLines = 1
            )
            Text(
                text = stringResource(entry.roleRes),
                style = MaterialTheme.typography.labelSmall,
                color = CryoGlassColors.Frost.copy(alpha = 0.8f),
                maxLines = 3
            )
        }
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .border(1.dp, CryoGlassColors.Ice.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                modifier = Modifier.size(15.dp),
                painter = painterResource(R.drawable.ic_link),
                contentDescription = null,
                tint = CryoGlassColors.Ice
            )
        }
    }
}
