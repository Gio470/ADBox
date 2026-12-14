package dev.adbox.toolkit.model

import dev.adbox.toolkit.adb.AdbResponses

internal fun quote(value:String)=AdbResponses.quote(value)
internal fun normalizeFastboot(value:String):String {
    val input=value.trim().removePrefix("fastboot ").trim()
    val words=input.split(Regex("\\s+"))
    return when{words.size==2&&words[0]in listOf("getvar","erase","set_active")->"${words[0]}:${words[1]}";input=="reboot bootloader"->"reboot-bootloader";input=="reboot fastboot"->"reboot-fastboot";input=="reboot recovery"->"reboot-recovery";else->input}
}
internal fun formatBytes(bytes:Long):String=when{bytes>=1073741824->String.format(java.util.Locale.US,"%.1f GB",bytes/1073741824.0);bytes>=1048576->String.format(java.util.Locale.US,"%.1f MB",bytes/1048576.0);bytes>=1024->String.format(java.util.Locale.US,"%.1f KB",bytes/1024.0);else->"$bytes B"}
