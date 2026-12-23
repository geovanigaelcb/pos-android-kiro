package com.example.puntodeventa.ui.access

import android.content.SharedPreferences
import com.example.puntodeventa.data.repository.AccessRepository
import com.example.puntodeventa.data.repository.Area
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.mockk.every
import io.mockk.mockk

class AccessViewModelTest : StringSpec({

    /** Preferences that only live in [saved]. */
    fun prefs(saved: MutableMap<String, Any?>): SharedPreferences {
        val editor = mockk<SharedPreferences.Editor>(relaxed = true)
        every { editor.putString(any(), any()) } answers { saved[firstArg()] = secondArg<String?>(); editor }
        every { editor.putStringSet(any(), any()) } answers { saved[firstArg()] = secondArg<Set<String>?>(); editor }
        val prefs = mockk<SharedPreferences>()
        every { prefs.edit() } returns editor
        every { prefs.getString(any(), any()) } answers { saved[firstArg()] as String? ?: secondArg() }
        @Suppress("UNCHECKED_CAST")
        every { prefs.getStringSet(any(), any()) } answers { saved[firstArg()] as Set<String>? ?: secondArg() }
        return prefs
    }

    "only cancelling asks for the password until the administrator says so" {
        val vm = AccessViewModel(AccessRepository(prefs(mutableMapOf()))) { 0L }
        for (area in Area.entries - Area.CANCEL) {
            var opened = false
            vm.request(area) { opened = true }
            opened shouldBe true
        }
        vm.state.value.askingFor shouldBe null
        vm.requestAdmin { }
        vm.state.value.askingFor shouldNotBe null
    }

    "the password for one cancellation opens nothing else" {
        val vm = AccessViewModel(AccessRepository(prefs(mutableMapOf()))) { 0L }
        var done = 0
        vm.requestOnce(Area.CANCEL) { done++ }
        done shouldBe 0
        vm.submit("141592")
        done shouldBe 1
        vm.state.value.unlocked shouldBe false
        vm.requestOnce(Area.CANCEL) { done++ }
        done shouldBe 1
    }

    "a closed part opens with 141592 and closes again when selling" {
        val vm = AccessViewModel(AccessRepository(prefs(mutableMapOf()))) { 0L }
        vm.setLocked(Area.STATS, true)
        var opened = 0
        vm.request(Area.STATS) { opened++ }
        opened shouldBe 0
        vm.submit("000000")
        vm.state.value.error shouldNotBe null
        opened shouldBe 0
        vm.submit("141592")
        opened shouldBe 1
        vm.request(Area.STATS) { opened++ }
        opened shouldBe 2
        vm.lock()
        vm.request(Area.STATS) { opened++ }
        opened shouldBe 2
        vm.cancel()
        vm.submit("141592")
        opened shouldBe 2
    }

    "the new password replaces the old one and is not stored as it is" {
        val saved = mutableMapOf<String, Any?>()
        val repository = AccessRepository(prefs(saved))
        val vm = AccessViewModel(repository) { 0L }
        vm.changePassword("abc", "abc") shouldNotBe null
        vm.changePassword("tacos1", "tacos2") shouldNotBe null
        repository.usesDefault shouldBe true
        vm.changePassword("tacos1", "tacos1") shouldBe null
        repository.check("tacos1") shouldBe true
        repository.check("141592") shouldBe false
        saved.values.none { it == "tacos1" } shouldBe true
        // It is still the same after opening the app again.
        AccessRepository(prefs(saved)).check("tacos1") shouldBe true
    }

    "five mistakes make it wait half a minute" {
        var time = 0L
        val vm = AccessViewModel(AccessRepository(prefs(mutableMapOf()))) { time }
        var opened = false
        vm.requestAdmin { opened = true }
        repeat(5) { vm.submit("x") }
        vm.submit("141592")
        opened shouldBe false
        vm.state.value.error!! shouldContain "Espera 30"
        time = 30_000
        vm.submit("141592")
        opened shouldBe true
    }

    "it closes after two minutes away, not after choosing a file" {
        var time = 0L
        val vm = AccessViewModel(AccessRepository(prefs(mutableMapOf()))) { time }
        vm.requestAdmin { }
        vm.submit("141592")
        vm.onAppHidden()
        time = 60_000
        vm.onAppShown()
        vm.state.value.unlocked shouldBe true
        vm.onAppHidden()
        time = 180_000
        vm.onAppShown()
        vm.state.value.unlocked shouldBe false
    }
})
