const assert = require('node:assert/strict');
const { test } = require('node:test');
const { releaseTag, publishRelease } = require('./github-release.cjs');

const repo = { owner: 'UMC10th-PLIMAP', repo: 'plimap-be' };
const sha = 'a'.repeat(40);
const tag = 'v2.0.0';
const pr = { number: 1, merged_at: '2026-12-18', merge_commit_sha: sha, title: '[Release] v2.0.0' };
const ref = { object: { type: 'commit', sha } };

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
        createRef: options => writes.push(options),
      },
      repos: {
        getReleaseByTag: options => {
          assert.equal(options.tag, tag);
          return read(release);
        },
        createRelease: options => {
          writes.push(options);
          return { data: { html_url: 'release-url' } };
        },
      },
    },
  };
  return { github, writes, run: () => publishRelease(github, repo, sha, { info: () => {} }) };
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
  const { run, writes } = fixture({ pulls: [newer, pr] });
  await run();
  assert.deepEqual(writes, [
    { ...repo, ref: 'refs/tags/v2.0.0', sha },
    { ...repo, tag_name: tag, target_commitish: sha, name: 'PLIMAP v2.0.0', generate_release_notes: true },
  ]);
});

test('해당 SHA에 병합된 정기 배포 PR이 없으면 건너뛴다', async () => {
  const { run, writes } = fixture({ pulls: [{ ...pr, merged_at: null }, { ...pr, merge_commit_sha: 'other' }] });
  await run();
  assert.deepEqual(writes, []);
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
