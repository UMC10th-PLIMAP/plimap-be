function releaseTag(title) {
  const match = /^\[Release\] +(v(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)\.(?:0|[1-9]\d*))(?: +.+)?$/.exec(title);
  if (!match) {
    throw new Error('정기 배포 PR 제목은 "[Release] v2.0.0" 형식으로 시작해 주세요.');
  }
  return match[1];
}

async function getIfExists(request) {
  try {
    return (await request()).data;
  } catch (error) {
    if (error.status !== 404) throw error;
    return null;
  }
}

async function prepareRelease(github, repo, sha, core) {
  // 기본 브랜치가 develop이므로 main에 병합된 PR을 명시적으로 조회한다.
  const pulls = await github.paginate(github.rest.pulls.list, {
    ...repo, base: 'main', head: `${repo.owner}:develop`, state: 'closed', per_page: 100,
  });
  const pr = pulls.find(pull => pull.merged_at && pull.merge_commit_sha === sha);
  if (!pr) {
    core.info('No merged develop → main PR for this commit. Skipping release.');
    return '';
  }

  const tag = releaseTag(pr.title);
  await checkRelease(github, repo, tag, sha);
  core.info(`Release PR #${pr.number}: ${tag} (${sha})`);
  return tag;
}

// 병합 전에는 새 버전만 허용하고, 배포 재시도 시 같은 커밋의 태그는 재사용한다.
async function checkRelease(github, repo, tag, sha) {
  const { git, repos } = github.rest;
  const existing = await getIfExists(() => git.getRef({ ...repo, ref: `tags/${tag}` }));
  if (existing && !sha) {
    throw new Error(`${tag} 태그가 이미 존재합니다. 새 버전을 지정해 주세요.`);
  }
  if (existing && (existing.object.type !== 'commit' || existing.object.sha !== sha)) {
    throw new Error(`${tag} 태그가 배포 커밋 ${sha}을 직접 가리키지 않습니다.`);
  }

  const release = await getIfExists(() => repos.getReleaseByTag({ ...repo, tag }));
  if (release && (!existing || release.draft || release.prerelease)) {
    throw new Error(`${tag} 기존 릴리스와 태그 상태를 확인해 주세요.`);
  }
  return { existing, release };
}

function withoutNewContributors(body) {
  let skipping = false;
  return body.split('\n').filter(line => {
    // Full Changelog는 Markdown 제목이 아니라 굵은 글씨로 시작한다.
    if (line.startsWith('## ') || line.startsWith('**Full Changelog**')) {
      skipping = line.trimEnd() === '## New Contributors';
    }
    return !skipping;
  }).join('\n');
}

async function publishRelease(github, repo, tag, sha, core) {
  const { existing, release } = await checkRelease(github, repo, tag, sha);
  if (release) {
    core.info(`Already published: ${release.html_url}`);
    return;
  }

  const target = { ...repo, tag_name: tag, target_commitish: sha };
  const { data: notes } = await github.rest.repos.generateReleaseNotes(target);
  const body = withoutNewContributors(notes.body);

  // 태그 생성 후 발행만 실패한 경우 같은 SHA의 태그를 재사용한다.
  if (!existing) {
    await github.rest.git.createRef({ ...repo, ref: `refs/tags/${tag}`, sha });
  }
  const { data } = await github.rest.repos.createRelease({
    ...target,
    name: `PLIMAP ${tag}`,
    body,
  });
  core.info(`Published ${tag}: ${data.html_url}`);
}

module.exports = { releaseTag, prepareRelease, checkRelease, publishRelease };
