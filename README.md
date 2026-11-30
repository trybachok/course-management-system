# Course Management System

## Требования

- JDK 25 и Maven.
- Запущенный Docker с Docker Compose.
- Свободный локальный порт `5432`.

## Локальный запуск

1. Выполнить команду, ввести пароль для PostgreSQL:

   ```bash
   read -rs POSTGRES_PASSWORD
   ```

2. Запустить PostgreSQL. При первой инициализации контейнер создаст базу `course-system` с пользователем `postgres`:

   ```bash
   POSTGRES_PASSWORD="$POSTGRES_PASSWORD" docker compose up -d
   ```

3. Запустить Spring Boot с тем же паролем. Приложение подключится к `jdbc:postgresql://localhost:5432/course-system`:

   ```bash
   SPRING_DATASOURCE_PASSWORD="$POSTGRES_PASSWORD" mvn spring-boot:run
   ```

Hibernate пересоздаёт таблицы при запуске приложения и удаляет их при штатном завершении (`ddl-auto=create-drop`).
