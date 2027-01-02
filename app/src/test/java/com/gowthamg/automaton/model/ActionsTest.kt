package com.gowthamg.automaton.model

import com.gowthamg.automaton.access.neededAccess
import com.gowthamg.automaton.script.suggestPermissions
import com.gowthamg.automaton.store.AutomationJson
import com.gowthamg.automaton.ui.common.appName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ActionsTest {

    private val everything = listOf(
        Action.Notify("Title", "It's \"quoted\"\n{battery}%"), Action.Alarm("Up", ""), Action.Speak("Hi"),
        Action.Ask("Sure?"), Action.ShowOnWidget(""), Action.SetSound(SoundMode.VIBRATE), Action.DoNotDisturb(false),
        Action.SetVolume(VolumeType.RING, 40), Action.Torch(true), Action.Vibrate, Action.OpenApp("com.example"),
        Action.ControlMedia(MediaCommand.NEXT), Action.SetBrightness(null), Action.SetBrightness(30),
        Action.SetScreenTimeout(60),
        Action.OpenLink("https://example.com"), Action.CopyText("{link}"), Action.Wait(5), Action.RunRoutine("id"),
        Action.RunCode("const a = 1;\ntoast(a); // done", "Says 1")
    )

    private fun automation(actions: List<Action>?) =
        Automation(name = "a", triggers = listOf(Trigger.Manual), script = actions?.toScript() ?: "code()", actions = actions)

    @Test
    fun `actions become a script that does them in order`() = assertEquals(
        """
        if (await atm.ask.choice('Turn the sound off?') !== 'Yes') return;
        atm.sound.setMode('silent');
        atm.sound.setVolume(0, { stream: 'media' });
        await atm.time.sleep(5000);
        atm.device.setTorch(false);
        """.trimIndent(),
        listOf(
            Action.Ask("Turn the sound off?"), Action.SetSound(SoundMode.SILENT),
            Action.SetVolume(VolumeType.MEDIA, 0), Action.Wait(5), Action.Torch(false)
        ).toScript()
    )

    @Test
    fun `media is controlled with the words the script takes`() = assertEquals(
        "atm.media.play();\natm.media.pause();\natm.media.next();\natm.media.previous();",
        MediaCommand.entries.map { Action.ControlMedia(it) }.toScript()
    )

    @Test
    fun `text can't break out of its quotes`() = assertEquals(
        """atm.clipboard.copy('it\'s \\\' \n\u2028 ${'$'}{x} `');""",
        listOf(Action.CopyText("it's \\' \n\u2028 \${x} `")).toScript()
    )

    @Test
    fun `placeholders are filled in and the battery is read once`() = assertEquals(
        """
        const info = await atm.device.info();
        atm.notify.show((atm.context.trigger.appName || '') + ': ' + info.battery + '%', { text: '' });
        try { await atm.speech.say(info.battery); } catch (e) { console.error(e.message); }
        """.trimIndent(),
        listOf(Action.Notify("{app}: {battery}%", ""), Action.Speak("{battery}")).toScript()
    )

    @Test
    fun `the date is the phone's own, also inside a link`() = assertEquals(
        "try { await atm.display.setWallpaper('https://example.com/?date=' + " +
            "encodeURIComponent(new Date().toLocaleDateString('en-CA')), { screen: 'lock' }); } catch (e) { console.error(e.message); }",
        listOf(Action.SetWallpaper("https://example.com/?date={date}", WallpaperScreen.LOCK)).toScript()
    )

    @Test
    fun `code stays as written, in a block of its own`() = assertEquals(
        "atm.device.vibrate(500);\n{\nconst {battery} = await atm.device.info(); // {text}\n}\natm.device.setTorch(true);",
        listOf(
            Action.Vibrate, Action.RunCode("const {battery} = await atm.device.info(); // {text}", ""), Action.Torch(true)
        ).toScript()
    )

    @Test
    fun `braces that aren't a placeholder stay`() =
        assertEquals("atm.clipboard.copy('{other} {}');", listOf(Action.CopyText("{other} {}")).toScript())

    @Test
    fun `placeholders are encoded inside a link but not as the link`() {
        assertEquals(
            "atm.apps.openUrl('https://example.com/?q=' + encodeURIComponent((atm.context.trigger.text || '')));",
            listOf(Action.OpenLink("https://example.com/?q={text}")).toScript()
        )
        assertEquals("atm.apps.openUrl((atm.context.trigger.url || ''));", listOf(Action.OpenLink("{link}")).toScript())
    }

    @Test
    fun `links get what the user left out`() {
        fun clean(url: String) = (listOf(Action.OpenLink(url)).cleaned().single() as Action.OpenLink).url
        assertEquals("https://example.com", clean(" example.com "))
        assertEquals("https://example.com:8080/a", clean("example.com:8080/a"))
        assertEquals("http://example.com", clean("http://example.com"))
        assertEquals("geo:0,0", clean("geo:0,0"))
        assertEquals("{link}", clean("{link}"))
    }

    @Test
    fun `what isn't filled in is a problem`() {
        listOf(
            Action.Notify(" ", "text"), Action.Alarm("", ""), Action.Speak(""), Action.Ask(""), Action.CopyText(""),
            Action.OpenApp(""), Action.OpenLink(""), Action.OpenLink("javascript:alert(1)"),
            Action.RunCode(" \n", "Does something")
        ).forEach { assertNotNull("$it", it.problem()) }
        everything.forEach { assertNull("$it", it.problem()) }
        assertNull(Action.OpenLink("example.com").problem())
    }

    @Test
    fun `a list needs something to do and time to do it`() {
        assertNotNull(emptyList<Action>().problem())
        assertNotNull(listOf(Action.Vibrate, Action.Ask("Sure?")).problem())
        assertNotNull(listOf(Action.Wait(180), Action.Wait(120)).problem())
        assertNull(everything.problem())
    }

    @Test
    fun `only placeholders the triggers have a value for are offered`() {
        assertEquals(listOf(Placeholder.BATTERY, Placeholder.DATE), Placeholder.offeredFor(listOf(Trigger.Manual)))
        assertEquals(
            listOf(Placeholder.BATTERY, Placeholder.DATE, Placeholder.TEXT, Placeholder.LINK),
            Placeholder.offeredFor(listOf(Trigger.Share))
        )
    }

    @Test
    fun `a text offers who sent it and what it says`() {
        assertEquals(
            listOf(Placeholder.BATTERY, Placeholder.DATE, Placeholder.SENDER, Placeholder.TEXT),
            Placeholder.offeredFor(listOf(Trigger.TextMessage(any = true)))
        )
    }

    @Test
    fun `every action survives a round trip`() {
        val saved = listOf(automation(everything), automation(null))
        assertEquals(saved, AutomationJson.decode(AutomationJson.encode(saved)))
    }

    @Test
    fun `actions from a newer version leave the script, which still runs`() {
        val json = """[{"id":"x","name":"x","script":"new()","triggers":[],"actions":[{"type":"future"}]}]"""
        val read = AutomationJson.decode(json).single()
        assertNull(read.actions)
        assertEquals("new()", read.script)
    }

    @Test
    fun `what runs is what the actions say`() {
        val json = """[{"id":"x","name":"x","script":"other()","triggers":[],"actions":[{"type":"vibrate"}]}]"""
        assertEquals("atm.device.vibrate(500);", AutomationJson.decode(json).single().script)
    }

    @Test
    fun `the wallpaper action`() {
        val action = Action.SetWallpaper("https://picsum.photos/1080/2400", WallpaperScreen.LOCK)
        val script = listOf(action).toScript()
        assertEquals(
            "try { await atm.display.setWallpaper('https://picsum.photos/1080/2400', { screen: 'lock' }); } " +
                "catch (e) { console.error(e.message); }", script
        )
        assertEquals(
            Permissions(network = setOf("picsum.photos"), granted = setOf(Permission.WALLPAPER)),
            suggestPermissions(script)
        )
        assertEquals(listOf<Action>(action), ActionJson.decode(ActionJson.encode(listOf(action))))
        assertEquals("Enter an image link", action.copy(url = " ").problem())
        assertEquals("Use a link that starts with http:// or https://", action.copy(url = "geo:1,2").problem())
        assertNull(action.copy(url = "example.com/a.jpg").problem())
        assertEquals(
            listOf(action.copy(url = "https://example.com/a.jpg")),
            listOf(action.copy(url = "example.com/a.jpg")).cleaned()
        )
    }

    @Test
    fun `screen actions call the display functions`() {
        val script = listOf(Action.SetBrightness(null), Action.SetBrightness(30), Action.SetScreenTimeout(60)).toScript()
        assertEquals("atm.display.setBrightness('auto');\natm.display.setBrightness(30);\natm.display.setTimeout(60);", script)
        assertEquals(Permissions(granted = setOf(Permission.DISPLAY)), suggestPermissions(script))
        val screen = listOf(automation(listOf(Action.SetScreenTimeout(60))))
        assertEquals(Access.SYSTEM_SETTINGS, screen.neededAccess(setOf(Access.SYSTEM_SETTINGS)))
    }

    @Test
    fun `access and permissions are found in the generated script`() {
        val quiet = listOf(automation(listOf(Action.DoNotDisturb(true))))
        assertEquals(Access.DO_NOT_DISTURB, quiet.neededAccess(setOf(Access.DO_NOT_DISTURB)))
        val quietCode = listOf(automation(listOf(Action.RunCode("atm.sound.setDoNotDisturb(true)", ""))))
        assertEquals(Access.DO_NOT_DISTURB, quietCode.neededAccess(setOf(Access.DO_NOT_DISTURB)))
        assertEquals(
            Permissions(granted = setOf(Permission.DEVICE_INFO, Permission.SOUND)),
            suggestPermissions(listOf(Action.Speak("{battery}")).toScript())
        )
    }

    @Test
    fun `running a routine names it by its ID`() {
        assertEquals("atm.routine.run('it\\'s');", listOf(Action.RunRoutine("it's")).toScript())
        assertNotNull(Action.RunRoutine("").problem())
        assertNull(Action.RunRoutine("a").problem())
        assertNull(Action.RunRoutine("a").problem(setOf("a")))
        assertNotNull(Action.RunRoutine("a").problem(setOf("b")))
    }

    @Test
    fun `a question leaves time for the waits after it`() {
        val actions = listOf(Action.Wait(30), Action.Ask("Sure?"), Action.Torch(true), Action.Wait(60), Action.Torch(false))
        assertEquals(60_000L, actions.waitingAfterAskMs())
        assertEquals(0L, listOf(Action.Wait(30)).waitingAfterAskMs())
    }
}
