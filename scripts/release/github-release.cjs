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

async function publishRelease(github, repo, sha, core) {
  // 기본 브랜치가 develop이므로 main에 병합된 PR을 명시적으로 조회한다.
  const pulls = await github.paginate(github.rest.pulls.list, {
    ...repo, base: 'main', head: `${repo.owner}:develop`, state: 'closed', per_page: 100,
  });
  const pr = pulls.find(pull => pull.merged_at && pull.merge_commit_sha === sha);
  if (!pr) {
    core.info('No merged develop → main PR for this commit. Skipping release.');
    return;
  }

  const tag = releaseTag(pr.title);
  const ref = `tags/${tag}`;
  const { git, repos } = github.rest;
  const existing = await getIfExists(() => git.getRef({ ...repo, ref }));
  if (existing && (existing.object.type !== 'commit' || existing.object.sha !== sha)) {
    throw new Error(`${tag} 태그가 배포 커밋 ${sha}을 직접 가리키지 않습니다.`);
  }

  const release = await getIfExists(() => repos.getReleaseByTag({ ...repo, tag }));
  if (release) {
    if (!existing || release.draft || release.prerelease) {
      throw new Error(`${tag} 기존 릴리스와 태그 상태를 확인해 주세요.`);
    }
    core.info(`Already published: ${release.html_url}`);
    return;
  }

  // 태그 생성 후 발행만 실패한 경우 같은 SHA의 태그를 재사용한다.
  if (!existing) {
    await git.createRef({ ...repo, ref: `refs/${ref}`, sha });
  }
  const { data } = await repos.createRelease({
    ...repo,
    tag_name: tag,
    target_commitish: sha,
    name: `PLIMAP ${tag}`,
    generate_release_notes: true,
  });
  core.info(`Published PR #${pr.number}: ${data.html_url}`);
}

module.exports = { releaseTag, publishRelease };
