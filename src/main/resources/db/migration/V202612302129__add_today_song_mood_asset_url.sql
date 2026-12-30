ALTER TABLE emotion_emoji
    ADD COLUMN asset_url VARCHAR(255);

UPDATE emotion_emoji
SET asset_url = 'https://storage.googleapis.com/plimap-prod-profile-images/mood-emojis/v1/' || LOWER(emoji_id) || '.svg'
WHERE emoji_id IN (
    'HAPPY', 'EXCITED_LOVE', 'EXCITED', 'OBSESSED', 'CONFIDENT', 'PROUD', 'HOPEFUL', 'GRATEFUL',
    'NEUTRAL', 'RELAXED', 'SOFT', 'SLEEPY', 'BLANK', 'NEED_COMFORT', 'RELIEVED', 'EXHAUSTED',
    'SENTIMENTAL', 'LONELY', 'NOSTALGIC', 'FRUSTRATED', 'SAD', 'HURT', 'ANGRY', 'ANXIOUS'
);

-- 기존 곡의 비활성 기분은 기존에 사용하던 이미지를 유지한다.
UPDATE emotion_emoji AS emoji
SET asset_url = 'https://cdn.jsdelivr.net/gh/jdecked/twemoji@17.0.2/assets/72x72/' || previous.code_point || '.png'
FROM (VALUES
    ('SUN', '2600'),
    ('BUTTERFLY', '1f98b'),
    ('LIGHTNING', '26a1'),
    ('FIRE', '1f525'),
    ('CLOUD', '2601'),
    ('LEAF', '1f343'),
    ('BUBBLES', '1fae7'),
    ('RAIN', '1f327'),
    ('MOON', '1f319'),
    ('SUNSET', '1f307'),
    ('STORM', '1f329')
) AS previous(emoji_id, code_point)
WHERE emoji.emoji_id = previous.emoji_id;

ALTER TABLE emotion_emoji
    ALTER COLUMN asset_url SET NOT NULL;
