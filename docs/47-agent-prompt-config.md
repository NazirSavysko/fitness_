# Agent Prompt — externalise all configuration

**Version 1.0**

> Short cross-cutting task. Give this to the agent together with `docs/` and the existing codebase.
> Run it now, before more modules are built — it gets harder with every hardcoded value added.

---

## ROLE

You are a senior Java backend engineer. The project must become deployable **purely by setting environment variables**. Nothing environment-specific may live in code or in a committed file.

`docs/28-configuration.md` is the specification, including the complete list of variables. Follow it exactly.

This is a refactoring task. Do not add features.

---

## 1. THE TARGET

Deploying on a clean machine must be exactly this:

```bash
git clone …
cp .env.example .env
# fill in .env
docker compose up -d
```

No file edits. No rebuild. No "and also change this line".

Changing the SMTP provider is three variables. Moving object storage is four. Rotating the database password is one. All of it done by somebody who never opens the source.

---

## 2. WHAT TO DO

### 2.1 Audit

Find every value that differs between machines or must not be public:

- database host, name, user, password;
- SMTP host, port, user, password, sender address;
- object storage endpoint, bucket, keys;
- signing key paths or contents;
- application and frontend URLs;
- CORS origins;
- token lifetimes;
- media limits — durations, sizes, counts, retention;
- log levels, Actuator exposure;
- anything else you find.

Report the list before changing it.

### 2.2 Replace

- Every one of them becomes `${VARIABLE}` in `application.yml`.
- **Defaults only for non-secret, universally identical values** — port numbers, pool sizes, log levels. A secret with a default is worse than a missing one: it starts and silently connects to the wrong thing.
- The same applies to `docker-compose.yml`: variable references only, no literal values.

### 2.3 Typed configuration

Group settings into `@ConfigurationProperties` records with `@Validated` and field constraints:

```java
@ConfigurationProperties("app.mail")
@Validated
public record MailProperties(
    @NotBlank String host,
    @Min(1) @Max(65535) int port,
    String username,
    String password,
    @NotBlank @Email String from,
    String fromName,
    boolean auth,
    boolean starttls
) {}
```

One group per concern: `app.auth`, `app.mail`, `app.storage`, `app.media`, `app.cors`.

**`System.getenv()` anywhere in the code is a defect.** Everything goes through typed properties.

### 2.4 Fail fast

The application must refuse to start when:

- a required variable is missing or blank;
- a value fails validation — negative limit, malformed URL, invalid email;
- the `prod` profile is active and any development flag is on;
- the `prod` profile is active and a development default is still in use;
- both `AUTH_PRIVATE_KEY_PATH` and `AUTH_PRIVATE_KEY_BASE64` are set, or neither is.

The failure message names the variable, says what it is for, and points at `.env.example`. A stack trace about a null field is not an acceptable message.

Write these checks as an `ApplicationRunner` or a `@PostConstruct` validator that runs **before** anything opens a connection.

### 2.5 Profiles

Exactly two: `dev` and `prod`. Table in `docs/28` §28.5 defines the differences.

Development flags are **impossible** in production, not merely off. `app.auth.dev-auto-verify-email` set to true under `prod` stops the application.

**No `if (profile.equals("prod"))` in business logic.** The profile selects configuration; it never changes what a module does.

### 2.6 `.env.example`

Create it at the repository root, covering every variable from `docs/28` §28.6. For each: a comment explaining what it is, an example value, and a `# СЕКРЕТ` marker on secrets.

It is documentation, not a leftover. Somebody opening it must be able to deploy from it alone.

### 2.7 Secrets hygiene

- `.gitignore`: `.env`, `keys/`, `*.pem`, `*.p12`, `*.jks`.
- No secret is ever logged, including at startup and inside exception messages.
- Actuator endpoints exposing environment or configuration are disabled under `prod`; if exposed at all, values are masked.
- Check the git history for already-committed secrets and **report anything you find** — do not attempt to rewrite history yourself.

### 2.8 Mail

Use `spring-boot-starter-mail`. All SMTP settings from variables.

Verify against two configurations without touching code:

1. Mailpit for development — no authentication, port 1025.
2. A real SMTP provider — authentication on, STARTTLS on, port 587.

If switching between them requires anything other than variables, it is not done.

---

## 3. TESTING

1. The application starts with a complete `.env`.
2. The application **refuses to start** with each required variable removed, one at a time, and the message names that variable.
3. A development flag under the `prod` profile prevents startup.
4. Setting both key variables, or neither, prevents startup.
5. An invalid value — negative retention, malformed URL, bad email — prevents startup.
6. No secret appears in the startup log at DEBUG level. Assert this against captured log output.
7. Media limits actually come from configuration: set a limit to 1 in a test and confirm the second upload is rejected.
8. Token lifetimes come from configuration.
9. Integration tests pass with configuration supplied by Testcontainers, without a checked-in `.env`.

---

## 4. DEFINITION OF DONE

- [ ] No literal environment-specific value remains in `application.yml`, `docker-compose.yml`, or any Java file.
- [ ] `.env.example` covers every variable in `docs/28` §28.6, with comments.
- [ ] `.gitignore` covers `.env`, `keys/`, `*.pem`.
- [ ] Every setting reaches the code through typed `@ConfigurationProperties`.
- [ ] `System.getenv()` appears nowhere.
- [ ] Startup validation exists and produces readable messages.
- [ ] Development flags cannot be enabled under `prod`.
- [ ] Mail works against Mailpit and against a real SMTP provider by variables alone.
- [ ] The clone → copy → fill → up sequence works on a clean machine.
- [ ] All tests from §3 pass; the existing suite still passes.

---

## 5. ANTI-GOALS

- No default value for any secret.
- No `System.getenv()`.
- No profile checks inside business logic.
- No third profile.
- No separate build or branch per environment.
- No multi-line PEM inside an environment variable — path or base64 only.
- No secrets in tests, fixtures or example files.
- No configuration server, no Vault, no cloud secret manager. Environment variables are enough at this size; adding an external secret store now is complexity without a problem.

---

## 6. ON FINISHING

Report:

1. The full list of values you externalised, grouped by concern.
2. Anything you found hardcoded that is **not** in `docs/28` §28.6 — the document needs updating.
3. Any secret found in the repository or in git history.
4. The exact startup-failure messages, so I can check they are actually readable.
5. What still cannot be changed without touching code, if anything.
