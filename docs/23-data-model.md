# 23. Модель данных

**Статус: обязательно к реализации. Версия 1.2**

Схемы по модулям. Имена таблиц и полей — рабочие, могут уточняться, но **структура и связи фиксированы**.

Ключевой принцип всей модели:

> **План и факт — раздельные данные.** Изменение программы не меняет уже сохранённую историю. Тренировка хранит снимок значений, а не ссылку на план.

Второй принцип:

> **Вес и повторения живут только на ступени**, никогда на подходе. Обычный подход — это подход с одной ступенью. Иначе появятся два места хранения одного и того же и два разных пути расчёта.

---

## 23.1. Схема `user`

```
user_profile
  id                  uuid, = идентификатор из системы авторизации
  first_name          text
  last_name           text
  birth_date          date
  gender              enum(MALE, FEMALE, UNSPECIFIED)
  height_cm           numeric
  experience_level    enum(BEGINNER, INTERMEDIATE, ADVANCED)
  goal                enum(MUSCLE, WEIGHT_LOSS, STRENGTH, ENDURANCE, MAINTENANCE)
  activity_level      enum(LOW, MEDIUM, HIGH)
  photo_media_id      uuid → media.file
  created_at, updated_at

user_settings
  user_id             uuid → user_profile
  language            text
  timezone            text
  weight_unit         enum(KG, LB)
  length_unit         enum(CM, IN)
  rest_timer_sound    bool
  rest_timer_vibrate  bool

user_weight_log
  id                  uuid
  user_id             uuid → user_profile
  weight_kg           numeric        -- всегда в килограммах
  measured_at         timestamptz

trainer_profile
  user_id             uuid → user_profile
  about               text
  experience_years    int
  education           text
  accepting_clients   bool
  created_at, updated_at

trainer_specialization
  trainer_user_id     uuid → trainer_profile
  specialization_id   uuid → справочник

trainer_link
  id, trainer_user_id, url, title
```

---

## 23.2. Схема `exercise`

```
exercise
  id                  uuid
  name                text
  description         text            -- техника выполнения
  common_mistakes     text
  primary_muscle_id   uuid → muscle_group
  movement_type       enum(PRESS, PULL, SQUAT, HINGE, EXTENSION, FLEXION,
                           ABDUCTION, TWIST, CARDIO)
  measurement_type    enum(WEIGHT_REPS, REPS_ONLY, TIME, DISTANCE_TIME)
  character           enum(COMPOUND, ISOLATION)
  difficulty          enum(BEGINNER, INTERMEDIATE, ADVANCED)
  laterality          enum(BILATERAL, UNILATERAL)
  image_media_id      uuid → media.file
  is_custom           bool
  owner_user_id       uuid            -- null для общих
  is_hidden           bool            -- логическое удаление
  created_at, updated_at

exercise_secondary_muscle
  exercise_id, muscle_group_id

exercise_equipment
  exercise_id, equipment_id

exercise_video_link                   -- внешние обучающие видео
  id
  exercise_id
  provider            enum(YOUTUBE, VIMEO)
  video_key           text            -- извлечённый идентификатор, не вся ссылка
  start_seconds       int
  title               text
  order_index         int

exercise_alternative
  exercise_id, alternative_exercise_id

exercise_favorite
  user_id, exercise_id

exercise_submission                   -- предложение в общий каталог
  id, exercise_id, author_user_id,
  status enum(PENDING, ACCEPTED, REJECTED, WITHDRAWN),
  reviewed_by, reviewed_at, reject_reason

-- справочники
muscle_group   (id, name, body_part, order_index)
equipment      (id, name, order_index)
specialization (id, name)
```

`measurement_type` **не меняется** после первого использования упражнения в тренировке.

---

## 23.3. Схема `plan` — намерение

Пять уровней: программа → день → блок → упражнение → плановый подход → плановая ступень.

```
training_plan
  id                  uuid
  owner_user_id       uuid            -- чья программа
  author_user_id      uuid            -- кто составил (тренер или сам)
  name                text
  description         text
  goal                enum(...)
  level               enum(...)
  duration_weeks      int
  kind                enum(PERSONAL, TEMPLATE)
  status              enum(DRAFT, ACTIVE, INACTIVE, ARCHIVED)
  created_at, updated_at

plan_day
  id                  uuid
  plan_id             uuid → training_plan
  name                text
  order_index         int
  note                text

plan_block                            -- ключевой уровень: суперсеты
  id                  uuid
  plan_day_id         uuid → plan_day
  type                enum(SINGLE, SUPERSET, TRISET, GIANT_SET, CIRCUIT)
  order_index         int
  rounds              int             -- для SINGLE = количество подходов
  rest_after_round_sec int
  rest_inside_round_sec int           -- 0 для суперсета, задаётся для CIRCUIT
  note                text

plan_block_exercise
  id                  uuid
  plan_block_id       uuid → plan_block
  exercise_id         uuid → exercise.exercise
  order_index         int             -- значим внутри суперсета
  target_reps_min     int
  target_reps_max     int             -- равен min, если не диапазон
  target_weight_kg    numeric
  target_percent_1rm  numeric
  tempo               text            -- "3-1-1-0"
  rest_sec            int             -- переопределяет отдых блока
  last_set_to_failure bool
  planned_technique   enum(NORMAL, DROPSET, REST_PAUSE)
  note                text
  detailed_mode       bool            -- подходы заданы по отдельности

-- ВАЖНО: plan_set заполняется ТОЛЬКО при detailed_mode = true.
-- В простом режиме подходы не хранятся: их количество берётся из
-- plan_block.rounds, а параметры — из plan_block_exercise.
-- Экран тренировки разворачивает их при старте.

plan_set                              -- только при detailed_mode
  id                  uuid
  plan_block_exercise_id uuid
  set_number          int
  purpose             enum(WARMUP, WORKING)
  technique           enum(NORMAL, DROPSET, REST_PAUSE)
  to_failure          bool
  forced_reps         bool
  cheating            bool

plan_set_step
  id                  uuid
  plan_set_id         uuid → plan_set
  step_number         int
  weight_kg           numeric
  reps                int
  duration_sec        int
  distance_m          numeric

plan_exercise_alternative             -- «если тренажёр занят»
  plan_block_exercise_id, exercise_id
```

---

## 23.4. Схема `workout` — факт

Полностью повторяет структуру плана, но хранит **копию**, а не ссылку.

```
workout_session
  id                  uuid            -- СОЗДАЁТСЯ НА КЛИЕНТЕ при старте
  user_id             uuid
  plan_id             uuid            -- nullable, справочно
  plan_day_id         uuid            -- nullable: null = свободная тренировка
  day_name            text            -- копия названия на момент старта
  status              enum(IN_PROGRESS, COMPLETED, ABANDONED, CANCELLED)
  started_at          timestamptz
  finished_at         timestamptz
  user_timezone       text            -- для определения даты тренировки
  note                text
  -- рассчитанные показатели, считаются один раз при сохранении
  total_tonnage_kg    numeric
  total_reps          int
  total_sets          int             -- считается ПО УПРАЖНЕНИЯМ
  fatigue_index       numeric
  duration_sec        int

workout_block
  id                  uuid
  session_id          uuid → workout_session
  type                enum(SINGLE, SUPERSET, TRISET, GIANT_SET, CIRCUIT)
  order_index         int
  planned_rounds      int
  completed_rounds    int
  rest_after_round_sec int

workout_exercise
  id                  uuid
  workout_block_id    uuid → workout_block
  exercise_id         uuid            -- ссылка на каталог, только по id
  exercise_name       text            -- КОПИЯ названия на момент тренировки
  measurement_type    enum(...)       -- КОПИЯ типа измерения
  order_index         int
  note                text
  skipped             bool
  -- показатели упражнения
  tonnage_kg          numeric
  reps                int
  working_sets        int
  fatigue_last_pct    numeric
  fatigue_avg_pct     numeric

workout_set
  id                  uuid
  workout_exercise_id uuid → workout_exercise
  set_number          int
  round_number        int             -- номер круга для суперсета
  purpose             enum(WARMUP, WORKING)
  technique           enum(NORMAL, DROPSET, REST_PAUSE)
  to_failure          bool
  forced_reps         bool
  cheating            bool
  rpe                 numeric         -- субъективная тяжесть 1–10
  completed_at        timestamptz
  rest_taken_sec      int
  -- плановые значения, скопированные при старте
  planned_weight_kg   numeric
  planned_reps        int
  -- показатели подхода
  tonnage_kg          numeric         -- сумма по ступеням
  total_reps          int             -- сумма по ступеням
  estimated_1rm       numeric         -- ПО ПЕРВОЙ СТУПЕНИ
  fatigue_pct         numeric

workout_set_step                      -- у обычного подхода ровно одна
  id                  uuid
  workout_set_id      uuid → workout_set
  step_number         int
  weight_kg           numeric
  reps                int
  duration_sec        int
  distance_m          numeric

workout_video                         -- привязка видео к подходу
  id
  workout_set_id      uuid → workout_set
  media_file_id       uuid → media.file
  uploaded_at

personal_record
  id
  user_id
  exercise_id
  record_type         enum(MAX_WEIGHT, MAX_REPS, MAX_SET_TONNAGE,
                           MAX_ESTIMATED_1RM, MAX_EXERCISE_TONNAGE)
  value               numeric
  workout_set_id      uuid            -- где установлен
  achieved_at         timestamptz
```

**Обратите внимание на копии.** `exercise_name` и `measurement_type` дублируются в `workout_exercise` намеренно: если упражнение переименуют или скроют, история останется читаемой.

---

## 23.5. Схема `coaching`

```
coaching_relation
  id                  uuid
  trainer_user_id     uuid
  client_user_id      uuid
  status              enum(PENDING_TRAINER, PENDING_CLIENT, ACTIVE,
                           SUSPENDED, DECLINED, CANCELLED, EXPIRED, ENDED)
  requested_by        enum(TRAINER, CLIENT)
  request_message     text
  created_at
  started_at
  ended_at
  ended_by            uuid
  end_reason          text
```

Частичный уникальный индекс: у одного `client_user_id` может быть **не более одной** записи в статусе `ACTIVE` или `SUSPENDED`.

Проверка доступа — единственный метод `hasActiveRelation(trainerId, clientId)`, возвращает истину только для `ACTIVE`. Результат кэшируется, кэш сбрасывается при любой смене статуса.

---

## 23.6. Схема `chat`

```
conversation
  id, trainer_user_id, client_user_id, created_at, last_message_at

message
  id
  conversation_id
  sender_user_id
  body                text
  reply_to_message_id uuid
  ref_type            enum(NONE, WORKOUT, EXERCISE)   -- ссылка на объект
  ref_id              uuid
  is_deleted          bool
  created_at

message_attachment
  message_id, media_file_id

message_read
  conversation_id, user_id, last_read_message_id, read_at

workout_comment                       -- комментарий тренера к тренировке
  id, workout_session_id, trainer_user_id, body, created_at

video_comment
  id, workout_video_id, trainer_user_id, body, created_at
```

---

## 23.7. Схема `media`

```
media_file
  id                  uuid
  owner_user_id       uuid
  purpose             enum(PROFILE_PHOTO, EXERCISE_IMAGE,
                           MESSAGE_IMAGE, WORKOUT_VIDEO)
  storage_key         text            -- ключ во внешнем хранилище
  content_type        text
  size_bytes          bigint
  duration_sec        int             -- для видео
  status              enum(PENDING_UPLOAD, UPLOADED, DELETED)
  expires_at          timestamptz     -- срок хранения
  created_at, uploaded_at, deleted_at
```

Проверяется только владелец. Про тренеров модуль не знает.

---

## 23.8. Схема `notification`

```
notification
  id
  recipient_user_id
  type                text
  payload             jsonb
  idempotency_key     text UNIQUE     -- защита от повторной отправки
  created_at

notification_delivery
  id, notification_id
  channel             enum(EMAIL, PUSH)
  status              enum(QUEUED, SENT, FAILED)
  attempts            int
  last_attempt_at, sent_at, error

notification_settings
  user_id, type, enabled, digest_mode
```

---

## 23.9. Схема `admin`

```
admin_action_log
  id
  admin_user_id
  action              text
  target_type         text
  target_id           uuid
  reason              text
  ip_address          inet
  created_at
```

Только вставка. Обновление и удаление запрещены на уровне прав базы данных.

---

## 23.10. Индексы, о которых нельзя забыть

| Таблица | Индекс | Зачем |
|---|---|---|
| `workout_session` | `(user_id, started_at desc)` | Список тренировок и недельная сводка |
| `workout_session` | `(user_id, status)` частичный по `IN_PROGRESS` | Поиск активной тренировки |
| `workout_exercise` | `(exercise_id, workout_block_id)` | График прогресса по упражнению |
| `workout_set` | `(workout_exercise_id, set_number)` | Порядок подходов |
| `coaching_relation` | частичный уникальный по `client_user_id` при `ACTIVE`/`SUSPENDED` | Правило одного тренера |
| `coaching_relation` | `(trainer_user_id, status)` | Список клиентов |
| `exercise` | полнотекстовый по `name` | Поиск |
| `message` | `(conversation_id, created_at desc)` | Лента переписки |
| `personal_record` | `(user_id, exercise_id, record_type)` уникальный | Один рекорд каждого типа |
| `media_file` | `(status, expires_at)` | Фоновое удаление просроченного |
