-- Korean category names without middle dots (team rule: user-facing text uses keyboard characters only).
-- The app shows name_ko as is on chips and badges.
UPDATE room_categories SET name_ko = '맛집/카페' WHERE code = 'FOOD_CAFE';
UPDATE room_categories SET name_ko = '스터디/언어' WHERE code = 'STUDY_LANGUAGE';
UPDATE room_categories SET name_ko = '취미/문화' WHERE code = 'HOBBY_CULTURE';
UPDATE room_categories SET name_ko = '운동/야외' WHERE code = 'SPORTS_OUTDOOR';
UPDATE room_categories SET name_ko = '여행/탐방' WHERE code = 'TRAVEL_EXPLORE';
