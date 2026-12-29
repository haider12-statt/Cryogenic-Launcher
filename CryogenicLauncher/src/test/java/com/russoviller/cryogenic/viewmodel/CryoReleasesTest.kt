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

package com.russoviller.cryogenic.viewmodel

import com.russoviller.cryogenic.upgrade.parseReleaseApi
import com.russoviller.cryogenic.upgrade.parseReleasePage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A API e a página do GitHub têm que dar a mesma release. */
class CryoReleasesTest {
    private val repo = "RussoViller/Cryogenic-Launcher"
    private val down = "https://github.com/$repo/releases/download/CryogenicLauncher2.0.7hotfix"

    private val api = """{"tag_name":"CryogenicLauncher2.0.7hotfix","name":"Cryogenic Launcher r2.0.7 - Hotfix","html_url":"https://github.com/$repo/releases/tag/CryogenicLauncher2.0.7hotfix",
        "published_at":"2026-12-30T01:02:03Z","body":"### Fixed\n\n- A & B\n- **C** in [D](https://e.f/g)","assets":[
        {"name":"CryogenicLauncher-r2.0.7-arm64-v8a.apk","browser_download_url":"$down/CryogenicLauncher-r2.0.7-arm64-v8a.apk","size":2097152},
        {"name":"CryogenicLauncher-r2.0.7-arm64-v8a-IS.apk","browser_download_url":"$down/CryogenicLauncher-r2.0.7-arm64-v8a-IS.apk","size":2097152}]}"""

    private val page = """<meta property="og:url" content="/$repo/releases/tag/CryogenicLauncher2.0.7hotfix" />
        <h1 data-view-component="true" class="d-inline">Cryogenic Launcher r2.0.7 - Hotfix</h1>
        <relative-time class="no-wrap" prefix="" datetime="2026-12-30T01:02:03Z">30 Dec</relative-time>
        <div data-pjax="true" data-test-selector="body-content" class="markdown-body"><h3>Fixed</h3>
<ul>
<li>A &amp; B</li>
<li><strong>C</strong> in <a href="https://e.f/g" rel="nofollow">D</a></li>
</ul></div>"""

    private fun row(name: String) = """<li class="Box-row"><a href="/$repo/releases/download/CryogenicLauncher2.0.7hotfix/$name" rel="nofollow"><span>$name</span></a>
        <span class="text-sm-left">2 MB</span></li>"""

    @Test
    fun pageMatchesApi() {
        val a = parseReleaseApi(api, "")
        val p = parseReleasePage(page, row("CryogenicLauncher-r2.0.7-arm64-v8a.apk") + row("CryogenicLauncher-r2.0.7-arm64-v8a-IS.apk"), repo)
        assertEquals(a, p)
        val data = remoteDataOf(p!!)
        assertEquals("r2.0.7 HF", data.version)
        assertTrue(data.code > cryoVersionCode("r2.0.7")!!)
        assertTrue(cryoVersionCode("r2.0.0")!! < data.code)
        assertEquals(1, data.files.size)
    }

    @Test
    fun withoutFilesPointsToThePage() {
        val data = remoteDataOf(parseReleasePage(page, "", repo)!!)
        assertEquals("https://github.com/$repo/releases/tag/CryogenicLauncher2.0.7hotfix", data.files.single().uri)
        assertNull(parseReleasePage("<html>Sign in</html>", "", repo))
    }
}
