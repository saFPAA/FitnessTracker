CREATE INDEX idx_workouts_user_date_id ON workouts (user_id, date DESC, id DESC);
CREATE INDEX idx_workout_exercises_exercise_workout ON workout_exercises (exercise_id, workout_id);
CREATE INDEX idx_workout_sets_exercise_position ON workout_sets (workout_exercise_id, set_number, id);
