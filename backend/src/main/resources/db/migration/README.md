# Flyway classpath slot

Do **not** add `.sql` files here.

Canonical migrations: [`database/migrations/`](../../../../../../database/migrations/).
Maven packages those files onto `classpath:db/migration` at build / `spring-boot:run` time
(see `backend/pom.xml` `<resources>`).
