package de.systemglitch.app

import kotlin.random.Random

/** Rein fiktive Texte für die Simulation. Es passiert nichts davon wirklich. */
object FakeData {

    val alerts = listOf(
        "SYSTEM COMPROMISED" to "Ein unbekannter Prozess hat Systemrechte erlangt.\nTrenne das Gerät NICHT vom Netz.",
        "UNKNOWN PROCESS DETECTED" to "com.android.glitchd (PID 6666) läuft ohne gültige Signatur.",
        "Kernel panic" to "not syncing: Attempted to kill init!\nexitcode=0x0000000b",
        "Speicherfehler" to "0x7FFE41C0: Zugriff auf geschützten Bereich verweigert.",
        "Kamera" to "Eine unbekannte Anwendung greift auf die Kamera zu.",
        "Sicherheitswarnung" to "Dein Gerät ist nicht mehr sicher.\nJemand ist hier.",
        "Systemfehler" to "SystemUI wurde unerwartet beendet.",
        "WARNUNG" to "Ich sehe, dass du das liest.",
        "Akku" to "Akkutemperatur kritisch: 71 °C.\nGerät wird NICHT abgeschaltet.",
        "Verbindung" to "Unbekannte Verbindung zu 10.66.6.13 hergestellt.",
        "Berechtigung" to "glitchd hat sich selbst alle Berechtigungen erteilt.",
        "Deinstallation" to "Sicherheits-App wurde entfernt. Grund: unbekannt."
    )

    val messages = listOf(
        "Unbekannt" to "Ich bin schon in deinem Telefon.",
        "???" to "Dreh dich nicht um.",
        "Unbekannt" to "Warum antwortest du nicht?",
        "0xDEAD" to "Ich sehe dich.",
        "Unbekannt" to "Es gibt kein Entkommen.",
        "System" to "Du solltest nicht hier sein.",
        "Unbekannt" to "Schalt das Licht nicht aus.",
        "Unbekannt" to "Schöne Bilder. Ich behalte sie.",
        "???" to "Hinter dir.",
        "glitchd" to "Verbindung hergestellt. Ich bin da."
    )

    val lockPhrases = listOf(
        "ICH BIN NICHT ALLEIN",
        "ICH GEHORCHE",
        "ES IST HINTER MIR",
        "LASS MICH REIN",
        "ICH SEHE DICH AUCH"
    )

    val loadingLabels = listOf(
        "Lade Modul glitchd.ko",
        "Kopiere Dateien nach /dev/null/void",
        "Synchronisiere mit 10.66.6.13",
        "Deinstalliere Sicherheitssystem",
        "Scanne Kontakte",
        "Verschlüssele Speicher",
        "Übernehme Kamera-Treiber"
    )

    val bootLines = listOf(
        "[    0.000000] Booting SYSTEM_GLITCH kernel 6.6.6-glitch",
        "[    0.412133] glitchd: unsigned module loaded",
        "[    1.002931] selinux: permissive (forced)",
        "[    1.337000] mounting /data ... ok",
        "[    2.100420] watcher: attached to input0",
        "[    2.666666] glitchd: hello"
    )

    val bootLog = listOf(
        "[ OK ] Started Hardware abstraction",
        "[ OK ] Started SurfaceFlinger",
        "[WARN] checksum mismatch in /system/bin/sh",
        "[ OK ] Started glitchd.service",
        "[FAIL] Started Security Daemon",
        "[ OK ] Reached target Haunted Mode",
        "[!!!] WELCOME BACK"
    )

    val processes = listOf(
        "system_server", "surfaceflinger", "com.android.phone", "kworker/0:1",
        "glitchd", "watcher", "ghost.service", "libvoid.so", "sh -c ./.hidden",
        "adbd", "media.codec", "unknown_7f3a"
    )

    val suspicious = setOf("glitchd", "watcher", "ghost.service", "libvoid.so", "sh -c ./.hidden", "unknown_7f3a")

    private fun hex(digits: Int): String =
        Random.nextInt().toLong().and(0xFFFFFFFFL).toString(16).padStart(8, '0').takeLast(digits).uppercase()

    fun errorLine(): String {
        val msgs = listOf(
            "ACCESS VIOLATION", "STACK CORRUPTED", "WATCHDOG TIMEOUT", "UNKNOWN OPCODE",
            "HEAP OVERFLOW", "SIGNATURE INVALID", "PROCESS NOT FOUND", "INPUT REJECTED"
        )
        return "ERR_0x${hex(4)}: ${msgs.random()}"
    }

    fun randomTerminalLine(): TermLine? {
        val svc = listOf("netd", "vold", "glitchd", "audioserver", "watcher", "camerad").random()
        val path = listOf("/data/data/…", "/sdcard/…", "/system/lib64/…", "/proc/6666/mem", "/dev/binder").random()
        val cmd = listOf("whoami", "ls -la /root", "cat /dev/urandom > /dev/fb0", "./inject --silent", "ping -c 1 10.66.6.13", "kill -9 1").random()
        return when (Random.nextInt(9)) {
            0 -> TermLine(0, "[ OK ] started service $svc", LineKind.GREEN)
            1 -> TermLine(0, "[WARN] unexpected write at 0x${hex(8)}", LineKind.RED)
            2 -> TermLine(0, "root@android:/# $cmd", LineKind.WHITE)
            3 -> TermLine(0, "[ERR ] segfault at ${hex(8)} ip ${hex(8)} sp ${hex(8)}", LineKind.RED)
            4 -> TermLine(0, "scanning $path ... ${Random.nextInt(10, 9999)} entries", LineKind.GREEN)
            5 -> TermLine(0, "uplink: ${Random.nextInt(1, 255)}.${Random.nextInt(0, 255)}.${Random.nextInt(0, 255)}.${Random.nextInt(1, 255)}:${Random.nextInt(1000, 65000)} ESTABLISHED", LineKind.DIM)
            6 -> TermLine(0, "[!!!] ${listOf("THEY ARE WATCHING", "DO NOT TURN AROUND", "I AM INSIDE", "NO ONE IS COMING").random()}", LineKind.RED)
            7 -> TermLine(0, "mem: 0x${hex(8)} ${hex(8)} ${hex(8)} ${hex(8)}", LineKind.DIM)
            else -> TermLine(0, "permission denied: $path", LineKind.RED)
        }
    }
}
