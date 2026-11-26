package com.xuanhong.whale

import com.xuanhong.whale.data.Settings
import com.xuanhong.whale.data.activateProfile
import com.xuanhong.whale.data.defaultProfiles
import com.xuanhong.whale.data.withActiveProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * 改名容易被 withActiveProfile 的写回逻辑吃掉，这里专门盯住它：
 * 每次 update 都会把激活字段写回档案，名字不能在写回时被预设值覆盖。
 */
class ProfileRenameTest {

    private fun seed(): Settings = Settings(profiles = defaultProfiles()).withActiveProfile()

    @Test
    fun `renaming the active provider survives write-back`() {
        val s = seed()
        val id = s.providerId
        val renamed = s.copy(profiles = s.profiles.map { if (it.id == id) it.copy(name = "我的 DS") else it })
        val after = renamed.withActiveProfile()

        assertEquals("我的 DS", after.profiles.first { it.id == id }.name)
        assertEquals("我的 DS", after.currentProfile?.name)
    }

    @Test
    fun `renaming survives switching away and back`() {
        val s = seed()
        val first = s.providerId
        val renamed = s.copy(profiles = s.profiles.map { if (it.id == first) it.copy(name = "改名了") else it })

        val other = renamed.profiles.first { it.id != first }.id
        val switched = renamed.activateProfile(other).activateProfile(first)

        assertEquals("改名了", switched.currentProfile?.name)
        // 切来切去不能把别的服务商的名字也改掉
        assertNotEquals("改名了", switched.profiles.first { it.id == other }.name)
    }

    @Test
    fun `editing base url keeps the custom name`() {
        val s = seed()
        val id = s.providerId
        val renamed = s.copy(profiles = s.profiles.map { if (it.id == id) it.copy(name = "自用中转") else it })
        val edited = renamed.copy(baseUrl = "https://relay.example.com/v1").withActiveProfile()

        assertEquals("自用中转", edited.currentProfile?.name)
        assertEquals("https://relay.example.com/v1", edited.currentProfile?.baseUrl)
    }
}
