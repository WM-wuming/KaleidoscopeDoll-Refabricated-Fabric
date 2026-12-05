# Modrinth publishing

On `fabric`, the build workflow publishes to Modrinth after all matrix builds
and the GitHub Release job succeed. Pull requests do not publish. Each Minecraft
target uses its own JAR from the GitHub Release, the `fabric` loader, and a
version number such as `1.4.8-fabric+mc26.3`.

Configure the repository in **Settings > Secrets and variables > Actions**:

- Add the repository variable `MODRINTH_PROJECT_ID` with the ID of the mod
  project. Set that project's Source link to this GitHub repository.
- Add the repository secret `MODRINTH_TOKEN` with a Modrinth personal access
  token that can view the project and has `VERSION_CREATE` permission on it.

Without the project variable, the Modrinth job is skipped. Re-run the build on
`fabric` to retry failed uploads: already matching versions are skipped, and
manually published versions are left unchanged. Modrinth project review is
separate from uploading versions.
