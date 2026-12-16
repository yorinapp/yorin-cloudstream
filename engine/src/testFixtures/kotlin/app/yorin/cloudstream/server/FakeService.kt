package app.yorin.cloudstream.server

import app.yorin.cloudstream.admin.AddonInfo
import app.yorin.cloudstream.admin.ApiException
import app.yorin.cloudstream.admin.ExtensionService
import app.yorin.cloudstream.admin.ExtensionView
import app.yorin.cloudstream.admin.RepoView
import app.yorin.cloudstream.stremio.FakeApi
import app.yorin.cloudstream.stremio.StremioAddon

class FakeService : ExtensionService {
    val calls = mutableListOf<String>()
    val addon = StremioAddon("FakeProvider", "Fake Site", 1, null, listOf(FakeApi()))

    private fun ext(installed: Int?) = ExtensionView(
        "FakeProvider", "Fake Site", 2, installed, listOf("Movie"), "en", null, "d", 1, false, null,
    )

    override suspend fun repos(refresh: Boolean): List<RepoView> {
        calls += "repos refresh=$refresh"
        return listOf(RepoView("https://r.test/repo.json", "Repo", null, listOf(ext(null))))
    }

    override suspend fun addRepo(url: String): RepoView {
        calls += "addRepo $url"
        if (url.contains("bad")) throw ApiException(400, "This isn't a CloudStream repository")
        return RepoView(url, "Repo", null, listOf(ext(null)))
    }

    override suspend fun removeRepo(url: String): Boolean {
        calls += "removeRepo $url"
        return url.contains("known")
    }

    override suspend fun install(repoUrl: String, internalName: String): ExtensionView {
        calls += "install $repoUrl $internalName"
        if (internalName == "Missing") throw ApiException(404, "unknown extension Missing")
        return ext(2)
    }

    override suspend fun update(repoUrl: String, internalName: String): ExtensionView {
        calls += "update $repoUrl $internalName"
        return ext(2)
    }

    override suspend fun uninstall(internalName: String): Boolean {
        calls += "uninstall $internalName"
        return internalName == "FakeProvider"
    }

    override suspend fun addons() = listOf(AddonInfo("FakeProvider", "Fake Site"))

    override suspend fun addon(internalName: String) = addon.takeIf { internalName == "FakeProvider" }
}
