const assert = require('node:assert/strict');
const { test } = require('node:test');
const { releaseTag, checkRelease, prepareRelease, publishRelease } = require('./github-release.cjs');

const repo = { owner: 'UMC10th-PLIMAP', repo: 'plimap-be' };
const sha = 'a'.repeat(40);
const tag = 'v2.0.0';
const pr = { number: 1, merged_at: '2026-12-18', merge_commit_sha: sha, title: '[Release] v2.0.0' };
const ref = { object: { type: 'commit', sha } };
const core = { info: () => {} };
const changes = "## What's Changed\n* New Contributors 표시 수정 by @dev in #460";
const history = '**Full Changelog**: https://github.com/UMC10th-PLIMAP/plimap-be/commits/v2.0.0';
const contributors = '## New Contributors\n* @dev made their first contribution in #460';

function fixture({ pulls = [pr], existingRef, release } = {}) {
  const writes = [];
  function read(data) {
    if (!data) throw Object.assign(new Error('Not found'), { status: 404 });
    return { data };
  }
  const github = {
    paginate: async (method, options) => {
      assert.equal(method, github.rest.pulls.list);
      assert.equal(options.head, 'UMC10th-PLIMAP:develop');
      assert.equal(options.base, 'main');
      assert.equal(options.state, 'closed');
      return pulls;
    },
    rest: {
      pulls: { list: () => {} },
      git: {
        getRef: ({ ref }) => {
          assert.equal(ref, 'tags/v2.0.0');
          return read(existingRef);
        },
        createRef: options => {
          writes.push(options);
          existingRef = { object: { type: 'commit', sha: options.sha } };
        },
      },
      repos: {
        generateReleaseNotes: options => {
          assert.deepEqual(options, { ...repo, tag_name: tag, target_commitish: sha });
          return { data: { body: [changes, contributors, history].join('\n\n') } };
        },
        getReleaseByTag: options => {
          assert.equal(options.tag, tag);
          return read(release);
        },
        createRelease: options => {
          writes.push(options);
          release = { html_url: 'release-url' };
          return { data: release };
        },
      },
    },
  };
  return { github, writes, run: () => publishRelease(github, repo, tag, sha, core) };
}

test('정식 버전 뒤의 설명은 태그에서 제외한다', () => {
  assert.equal(releaseTag('[Release] v2.0.0'), tag);
  assert.equal(releaseTag('[Release] v2.0.0 - 2026-12-18 정기 배포'), tag);
  assert.equal(releaseTag('[Release] v10.22.301 정기 배포'), 'v10.22.301');
});

test('잘못된 제목과 버전 접미사를 거부한다', () => {
  for (const title of ['[Release] 2026-12-18 V2', '[Fix] v2.0.0', '[Release] 2.0.0',
    '[Release] v2.0', '[Release] v02.0.0', '[Release] v2.0.0-rc.1', '[Release] v2.0.0.1']) {
    assert.throws(() => releaseTag(title), /PR 제목/);
  }
});

test('최신 PR과 배포 PR이 달라도 배포 SHA에 태그와 정식 릴리스를 생성한다', async () => {
  const newer = { ...pr, merge_commit_sha: 'b'.repeat(40), title: '[Release] v2.0.1' };
  const { github, writes } = fixture({ pulls: [newer, pr] });
  const prepared = await prepareRelease(github, repo, sha, core);
  assert.equal(prepared, tag);
  assert.deepEqual(writes, []);
  await publishRelease(github, repo, prepared, sha, core);
  assert.deepEqual(writes, [
    { ...repo, ref: 'refs/tags/v2.0.0', sha },
    { ...repo, tag_name: tag, target_commitish: sha, name: 'PLIMAP v2.0.0', body: changes + '\n\n' + history },
  ]);
});

test('신규 기여자 섹션이 없으면 PR 목록과 버전 비교 링크를 그대로 발행한다', async () => {
  const { github, run, writes } = fixture();
  const body = changes + '\n\n**Full Changelog**: https://github.com/UMC10th-PLIMAP/plimap-be/compare/v1.9.0...v2.0.0';
  github.rest.repos.generateReleaseNotes = async () => ({ data: { body } });
  await run();
  assert.equal(writes[1].body, body);
});

test('신규 기여자 뒤에 다른 제목이 있으면 다음 섹션부터 보존한다', async () => {
  const { github, run, writes } = fixture();
  const body = [changes, contributors, '## Fixes', history].join('\n\n').replaceAll('\n', '\r\n');
  github.rest.repos.generateReleaseNotes = async () => ({ data: { body } });
  await run();
  assert.equal(writes[1].body, [changes, '## Fixes', history].join('\n\n').replaceAll('\n', '\r\n'));
});

test('릴리스 노트 생성에 실패하면 태그도 생성하지 않는다', async () => {
  const { github, run, writes } = fixture();
  github.rest.repos.generateReleaseNotes = async () => { throw new Error('notes failed'); };
  await assert.rejects(run, /notes failed/);
  assert.deepEqual(writes, []);
});

test('해당 SHA에 병합된 정기 배포 PR이 없으면 건너뛴다', async () => {
  const { github, writes } = fixture({ pulls: [{ ...pr, merged_at: null }, { ...pr, merge_commit_sha: 'other' }] });
  assert.equal(await prepareRelease(github, repo, sha, core), '');
  assert.deepEqual(writes, []);
});

test('PR 검사에서는 기존 태그를 거부하고 같은 배포를 재시도할 때만 재사용한다', async () => {
  const { github, writes } = fixture({ existingRef: ref });
  await assert.rejects(checkRelease(github, repo, tag), /이미 존재/);
  assert.equal(await prepareRelease(github, repo, sha, core), tag);
  assert.deepEqual(writes, []);
});

test('첫 배포의 발행 실패와 복구 전후 모두 다른 SHA의 같은 버전을 승인 전에 막는다', async () => {
  const other = 'b'.repeat(40);
  const { github, run, writes } = fixture({ pulls: [pr, { ...pr, number: 2, merge_commit_sha: other }] });
  await checkRelease(github, repo, tag);
  await checkRelease(github, repo, tag);
  assert.equal(await prepareRelease(github, repo, sha, core), tag);
  const createRelease = github.rest.repos.createRelease;
  github.rest.repos.createRelease = async () => { throw new Error('publish failed'); };
  await assert.rejects(run, /publish failed/);
  await assert.rejects(prepareRelease(github, repo, other, core), /배포 커밋/);
  github.rest.repos.createRelease = createRelease;
  await run();
  await assert.rejects(prepareRelease(github, repo, other, core), /배포 커밋/);
  assert.equal(writes.length, 2);
  assert.equal(writes[0].sha, sha);
  assert.equal(writes[1].target_commitish, sha);
});

test('승인 대기 중 생긴 태그 충돌을 배포 직전 재검사에서 거부한다', async () => {
  const { github, writes } = fixture();
  const prepared = await prepareRelease(github, repo, sha, core);
  github.rest.git.getRef = async () => ({ data: { object: { type: 'commit', sha: 'other' } } });
  await assert.rejects(checkRelease(github, repo, prepared, sha), /배포 커밋/);
  assert.deepEqual(writes, []);
});

test('승인 대기 중 PR 제목이 수정돼도 준비 단계에서 검증한 버전으로 발행한다', async () => {
  const edited = { ...pr };
  const { github, writes } = fixture({ pulls: [edited] });
  const prepared = await prepareRelease(github, repo, sha, core);
  edited.title = '[Release] v2.0.1';
  await checkRelease(github, repo, prepared, sha);
  await publishRelease(github, repo, prepared, sha, core);
  assert.equal(writes[1].tag_name, tag);
});

test('같은 커밋의 릴리스를 다시 발행하지 않는다', async () => {
  const { run, writes } = fixture({ existingRef: ref, release: { html_url: 'release-url' } });
  await run();
  assert.deepEqual(writes, []);
});

test('태그 생성 후 재시도하면 릴리스만 발행한다', async () => {
  const { run, writes } = fixture({ existingRef: ref });
  await run();
  assert.equal(writes.length, 1);
  assert.equal(writes[0].tag_name, tag);
});

test('다른 SHA의 태그를 변경하거나 발행하지 않는다', async () => {
  const { run, writes } = fixture({ existingRef: { object: { type: 'commit', sha: 'other' } } });
  await assert.rejects(run, /배포 커밋/);
  assert.deepEqual(writes, []);
});

test('동일한 이름의 사전 출시 릴리스를 덮어쓰지 않는다', async () => {
  const { run, writes } = fixture({ existingRef: ref, release: { prerelease: true } });
  await assert.rejects(run, /기존 릴리스/);
  assert.deepEqual(writes, []);
});

test('태그 생성 중 충돌하면 릴리스를 발행하지 않는다', async () => {
  const { github, run, writes } = fixture();
  github.rest.git.createRef = async () => { throw new Error('Reference already exists'); };
  await assert.rejects(run, /Reference already exists/);
  assert.deepEqual(writes, []);
});

test('조회 권한 오류를 태그가 없는 경우로 처리하지 않는다', async () => {
  const { github, run, writes } = fixture();
  github.rest.git.getRef = async () => { throw Object.assign(new Error('Forbidden'), { status: 403 }); };
  await assert.rejects(run, /Forbidden/);
  assert.deepEqual(writes, []);
});
