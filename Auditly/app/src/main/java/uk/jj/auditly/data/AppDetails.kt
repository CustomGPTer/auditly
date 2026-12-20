// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.data

import android.content.Context
import android.content.pm.ComponentInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Locale

data class CertInfo(val subject: String, val issuer: String, val sha256: String, val validFrom: String, val validTo: String, val algorithm: String)

enum class ComponentKind(val title: String) { ACTIVITY("Screens (activities)"), SERVICE("Background services"), RECEIVER("Broadcast receivers"), PROVIDER("Content providers") }

data class ComponentRow(val kind: ComponentKind, val name: String, val exported: Boolean, val permission: String?, val enabled: Boolean)

/** Extra details loaded only when someone opens an app. */
interface DetailSource {
    suspend fun certificates(pkg: String): List<CertInfo>
    suspend fun components(pkg: String): List<ComponentRow>
    suspend fun manifest(app: AppEntry): String
}

class DeviceDetails(context: Context) : DetailSource {
    private val pm = context.applicationContext.packageManager

    @Suppress("DEPRECATION")
    private fun info(pkg: String, flags: Int): PackageInfo =
        if (Build.VERSION.SDK_INT >= 33) pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(flags.toLong()))
        else pm.getPackageInfo(pkg, flags)

    override suspend fun certificates(pkg: String): List<CertInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val si = info(pkg, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo ?: return@runCatching emptyList()
            val sigs = if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
            val cf = CertificateFactory.getInstance("X.509")
            val df = SimpleDateFormat("d MMM yyyy", Locale.UK)
            sigs.orEmpty().map { s ->
                val bytes = s.toByteArray()
                val c = cf.generateCertificate(ByteArrayInputStream(bytes)) as X509Certificate
                CertInfo(
                    subject = c.subjectX500Principal.name,
                    issuer = c.issuerX500Principal.name,
                    sha256 = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(":") { "%02X".format(it) },
                    validFrom = df.format(c.notBefore), validTo = df.format(c.notAfter),
                    algorithm = c.sigAlgName,
                )
            }
        }.getOrDefault(emptyList())
    }

    override suspend fun components(pkg: String): List<ComponentRow> = withContext(Dispatchers.IO) {
        val base = PackageManager.MATCH_DISABLED_COMPONENTS
        val out = ArrayList<ComponentRow>()
        fun add(kind: ComponentKind, arr: Array<out ComponentInfo>?, perm: (ComponentInfo) -> String?) {
            arr?.forEach { out += ComponentRow(kind, it.name, it.exported, perm(it), it.enabled) }
        }
        runCatching { add(ComponentKind.ACTIVITY, info(pkg, base or PackageManager.GET_ACTIVITIES).activities) { (it as android.content.pm.ActivityInfo).permission } }
        runCatching { add(ComponentKind.SERVICE, info(pkg, base or PackageManager.GET_SERVICES).services) { (it as android.content.pm.ServiceInfo).permission } }
        runCatching { add(ComponentKind.RECEIVER, info(pkg, base or PackageManager.GET_RECEIVERS).receivers) { (it as android.content.pm.ActivityInfo).permission } }
        runCatching { add(ComponentKind.PROVIDER, info(pkg, base or PackageManager.GET_PROVIDERS).providers) { (it as android.content.pm.ProviderInfo).readPermission } }
        out
    }

    override suspend fun manifest(app: AppEntry): String = withContext(Dispatchers.IO) {
        val path = app.sourceDir ?: error("This app's package file is not readable")
        ManifestDecoder.decodeApk(path)
    }
}
