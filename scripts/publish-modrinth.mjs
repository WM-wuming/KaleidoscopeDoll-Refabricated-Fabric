import { createHash } from 'node:crypto';
import { readFile, readdir } from 'node:fs/promises';
import { join } from 'node:path';

const assets = 'modrinth-assets';
const dependencies = ['P7dR8mSH', '8BmcQJ2H', 'ohNO6lps'].map(project_id => ({
    project_id,
    dependency_type: 'required',
}));

async function publish() {
    const { MODRINTH_PROJECT_ID: project, MODRINTH_TOKEN: token, GITHUB_REPOSITORY: repository } = process.env;
    if (!project || !/^[A-Za-z0-9]+$/.test(project) || !token || !repository) {
        throw new Error('Set the MODRINTH_PROJECT_ID repository variable and MODRINTH_TOKEN Actions secret.');
    }

    async function api(path, options = {}) {
        const response = await fetch(`https://api.modrinth.com/v2/${path}`, {
            ...options,
            headers: { Authorization: token, 'User-Agent': `${repository} (GitHub Actions)` },
            redirect: 'error',
            signal: AbortSignal.timeout(45000),
        });
        if (!response.ok) {
            const body = await response.json().catch(() => ({}));
            throw new Error(`Modrinth ${options.method ?? 'GET'} ${path}: HTTP ${response.status}: ${
                body.description ?? body.error ?? response.statusText}`);
        }
        return response.json();
    }

    const properties = await readFile('gradle.properties', 'utf8');
    const version = properties.match(/^mod_version=([0-9][0-9A-Za-z.+-]*)\r?$/m)?.[1];
    if (!version) throw new Error('Missing or invalid mod_version in gradle.properties.');
    const changelog = (await readFile('modrinth-changelog.md', 'utf8')).trim();
    const files = (await readdir(assets)).sort();
    const suffix = `-fabric-${version}.jar`;
    const candidates = files.map(filename => {
        const game = filename.slice('kaleidoscopedoll-'.length, -suffix.length);
        if (!filename.startsWith('kaleidoscopedoll-') || !filename.endsWith(suffix)
                || !/^\d+\.\d+(?:\.\d+)?$/.test(game)) {
            throw new Error(`Unexpected GitHub Release asset: ${filename}`);
        }
        return { filename, game, number: `${version}+mc${game}` };
    });
    if (!candidates.length) throw new Error('No GitHub Release JARs found.');

    const [metadata, gameVersions, versions] = await Promise.all([
        api(`project/${project}`), api('tag/game_version'), api(`project/${project}/version`),
    ]);
    const source = `https://github.com/${repository}`.toLowerCase();
    if (metadata.project_type !== 'mod' || metadata.source_url?.replace(/\/$/, '').toLowerCase() !== source) {
        throw new Error('The selected Modrinth project is not a mod linked to this GitHub repository.');
    }
    const supportedGames = new Set(gameVersions.map(({ version }) => version));
    const uploads = [];
    for (const candidate of candidates) {
        const { filename, game, number } = candidate;
        if (!supportedGames.has(game)) throw new Error(`Unknown Modrinth Minecraft version: ${game}`);
        const jar = await readFile(join(assets, filename));
        const hash = createHash('sha512').update(jar).digest('hex');
        const sameTarget = entry => entry.loaders.includes('fabric') && entry.game_versions.includes(game);
        const existing = versions.find(entry => entry.version_number === number);
        if (existing) {
            if (!sameTarget(existing) || !existing.files.some(file => file.hashes.sha512 === hash)) {
                throw new Error(`Modrinth version ${number} already exists with a different target or JAR.`);
            }
            console.log(`Already published: ${number}`);
            continue;
        }
        // Preserve manually published versions that predate the per-Minecraft suffix.
        const legacy = versions.find(entry => entry.version_number === version && sameTarget(entry));
        if (legacy) {
            if (!legacy.files.some(file => file.hashes.sha512 === hash)) {
                console.warn(`::warning::Keeping existing manual Modrinth version ${version} for Minecraft ${game}; its JAR differs from GitHub.`);
            } else {
                console.log(`Already published manually: ${version} for Minecraft ${game}`);
            }
            continue;
        }
        uploads.push({ ...candidate, jar });
    }

    for (const { filename, game, number, jar } of uploads) {
        const form = new FormData();
        form.set('data', JSON.stringify({
            name: `${version} (Minecraft ${game})`,
            version_number: number,
            project_id: metadata.id,
            changelog,
            dependencies,
            game_versions: [game],
            loaders: ['fabric'],
            version_type: 'release',
            featured: false,
            file_parts: ['jar'],
            primary_file: 'jar',
        }));
        form.set('jar', new Blob([jar], { type: 'application/java-archive' }), filename);
        const uploaded = await api('version', { method: 'POST', body: form });
        console.log(`Published ${number} (${uploaded.id})`);
    }
}

try {
    await publish();
} catch (error) {
    console.error(error.message);
    process.exitCode = 1;
}
