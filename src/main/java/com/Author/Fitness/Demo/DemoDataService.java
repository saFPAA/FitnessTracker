package com.Author.Fitness.Demo;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

@Slf4j
@Service
@RequiredArgsConstructor
public class DemoDataService {

    private final JdbcTemplate jdbc;

    public void populate(Long userId, LocalDate today) {

        int sets = jdbc.update("""
                WITH guest AS (
                    SELECT u.id, CAST(? AS date) AS today
                    FROM users u
                    WHERE u.id = ? AND u.is_demo
                      AND NOT EXISTS (
                          SELECT 1 FROM workouts w
                          WHERE w.user_id = u.id
                      )
                ),

                plan(day_offset, title, pos, exercise, kg, step_kg, reps) AS (
                    VALUES
                        (0, 'Верх тела',     1, 'Жим лёжа',                60, 2.5,  8),
                        (0, 'Верх тела',     2, 'Жим стоя',                30, 2.5,  8),
                        (0, 'Верх тела',     3, 'Сгибание рук на бицепс',  10, 0.5, 12),

                        (2, 'Ноги и спина',  1, 'Приседания со штангой',   75, 2.5,  8),
                        (2, 'Ноги и спина',  2, 'Подтягивания',              0, 0.0,  6),

                        (4, 'Спина и руки',  1, 'Становая тяга',            90, 2.5,  5),
                        (4, 'Спина и руки',  2, 'Подтягивания',              0, 0.0,  7),
                        (4, 'Спина и руки',  3, 'Сгибание рук на бицепс',  10, 0.5, 10)
                ),

                schedule AS (
                    SELECT g.id AS user_id,
                           g.today,
                           p.*,
                           e.id AS exercise_id,
                           week_no,
                           g.today - 28 + week_no * 7
                               + p.day_offset AS workout_date
                    FROM guest g
                    CROSS JOIN generate_series(0, 4) AS weeks(week_no)
                    CROSS JOIN plan p
                    JOIN (
                        SELECT name, MIN(id) AS id
                        FROM exercises
                        GROUP BY name
                    ) e ON e.name = p.exercise
                    WHERE week_no < 4 OR p.day_offset = 0
                ),

                new_workouts AS (
                    INSERT INTO workouts (user_id, name, date)
                    SELECT DISTINCT user_id, title, workout_date
                    FROM schedule
                    RETURNING id, date
                ),

                new_exercises AS (
                    INSERT INTO workout_exercises (
                        workout_id,
                        exercise_id,
                        order_index
                    )
                    SELECT w.id, s.exercise_id, s.pos
                    FROM new_workouts w
                    JOIN schedule s ON s.workout_date = w.date
                    RETURNING id, workout_id, order_index
                )

                INSERT INTO workout_sets (
                    workout_exercise_id,
                    set_number,
                    reps_done,
                    weight
                )
                SELECT x.id,
                       n,
                       s.reps
                           + CASE WHEN s.kg = 0
                                  THEN s.week_no ELSE 0 END
                           - CASE WHEN n = 3
                                  THEN 1 ELSE 0 END,
                       s.kg + s.step_kg * s.week_no
                FROM new_exercises x
                JOIN new_workouts w ON w.id = x.workout_id
                JOIN schedule s ON s.workout_date = w.date
                               AND s.pos = x.order_index
                CROSS JOIN generate_series(1, 3) AS sets(n)
                WHERE w.date < s.today OR s.pos = 1
                """, today, userId);

        if (sets == 0) {
            log.warn("No demo sets created for user {}", userId);
        }
    }
}