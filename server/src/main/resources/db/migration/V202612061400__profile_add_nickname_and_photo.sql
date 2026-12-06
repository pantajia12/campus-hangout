-- Nickname: shown instead of the real name outside real-name meetup rooms.
-- photo_key: file name of the profile photo in the server's photo folder.
ALTER TABLE user_profiles ADD COLUMN nickname VARCHAR(20);
ALTER TABLE user_profiles ADD COLUMN photo_key VARCHAR(64);
