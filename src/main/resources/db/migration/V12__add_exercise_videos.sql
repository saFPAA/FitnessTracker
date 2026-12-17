UPDATE exercises AS e
SET video_url = 'https://www.youtube.com/watch?v=' || v.video_id
    FROM (VALUES
    ('Жим лёжа',               'Штанга',  'i4m99Lm7ekE'),
    ('Приседания со штангой',  'Штанга',  '8f4QpFoLO34'),
    ('Становая тяга',          'Штанга',  '6me_dMqwqCA'),
    ('Подтягивания',           'Турник',  'K5UVjeNCKmY'),
    ('Жим стоя',               'Штанга',  'rLTulc8Gbe8'),
    ('Сгибание рук на бицепс', 'Гантели', 'Y32eHjEtFUg')
) AS v(name, equipment, video_id)
WHERE e.id = (
    SELECT MIN(x.id)
    FROM exercises x
    WHERE x.name = v.name
    )
  AND e.equipment = v.equipment
  AND NULLIF(BTRIM(e.video_url), '') IS NULL;