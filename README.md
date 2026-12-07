# KYU Campus Grade

This is Group29's project for SPC 2401. We built a small grading system using
Java RMI. A lecturer types in marks and publishes them, and students who have
subscribed hear about it straight away, without having to keep checking.

## What it can do

- A lecturer can enter marks, look them up and publish them, all from another
  program or another computer.
- There are three kinds of users: admin, lecturer and student. Everyone logs in,
  and a student only gets to see their own marks.
- Students can subscribe to be told when marks are out. A subscription lasts 24
  hours, but the student program keeps renewing it for you while it's open.
- If we can't reach one student, we remove their subscription and still notify
  everyone else.
- If the network acts up, the client tries again. Sending the same mark twice
  this way won't save it twice.
- When something fails, it goes into a log with the date and time.

We wrote it in Java 21 using Java RMI, built it with Maven and tested it with
JUnit 5.

## Finding your way around

| Folder | What you'll find there |
|--------|------------------------|
| `src/main/java` | The system itself |
| `src/test/java` | Our unit and integration tests |
| `tests/performance` | How fast it runs, with graphs |
| `docs` | The report (PDF) and the class diagram |
| `evidence` | Logs and screenshots |

## Setting it up

You need Java and Maven. On Ubuntu, this installs both:

```bash
sudo apt install openjdk-21-jdk maven
```

Then go to the project folder and build:

```bash
mvn clean package
```

That runs the tests and gives you `target/kyu-campus-grade.jar`. If you only
want to run the tests, use `mvn clean test`.

Before starting the server, you need your own settings file. Copy the example,
open it and give each account a password of at least 8 characters:

```bash
cp .env.example .env
nano .env
```

Your passwords stay on your computer, because Git is told to ignore `.env`.

## Running it

You'll need three terminals, all opened in the project folder.

**First, the server.** It starts the RMI registry itself, so there's no need to
run `rmiregistry`.

```bash
set -a; source .env; set +a
java -jar target/kyu-campus-grade.jar
```

**Second, a student.**

```bash
java -cp target/kyu-campus-grade.jar com.kyu.campusgrade.notification.StudentNotificationClient
```

**Third, a lecturer (or the admin).**

```bash
java -cp target/kyu-campus-grade.jar com.kyu.campusgrade.client.GradeClient
```

## Try it out

1. In the student terminal, log in and type your student ID. It's `KYU001`
   unless you changed it. Choose `1` to subscribe.
2. In the lecturer terminal, log in, choose `1`, then enter `KYU001`, `SPC2401`
   and `78`.
3. Still as the lecturer, choose `3` and enter `SPC2401` to publish.
4. Go back to the student terminal. You should see the notification, along with
   the mark.

Watch your capital letters: `KYU001` and `kyu001` are treated as two different
students, and the same goes for unit codes.

## Using more than one computer

Swap in the real addresses from your network.

```bash
# on the server
export KYU_SERVER_HOSTNAME=192.168.1.10

# on each client
export KYU_CLIENT_HOSTNAME=192.168.1.20
java -cp target/kyu-campus-grade.jar com.kyu.campusgrade.client.GradeClient 192.168.1.10
```

The server needs TCP ports 1099 and 1100 open. Don't forget the student
computers: they have to accept incoming connections too, or the server has no way
of calling them back.

## Settings

You only have to fill in the accounts. Everything else works as it is, but you
can change it if you need to.

| Variable | Default | What it's for |
|----------|---------|---------------|
| `KYU_ADMIN_USERNAME`, `KYU_ADMIN_PASSWORD` | required | The admin account |
| `KYU_LECTURER_USERNAME`, `KYU_LECTURER_PASSWORD` | required | The lecturer account |
| `KYU_STUDENT_USERNAME`, `KYU_STUDENT_PASSWORD`, `KYU_STUDENT_ID` | required | The student account |
| `KYU_STUDENT2_USERNAME`, `KYU_STUDENT2_PASSWORD`, `KYU_STUDENT2_ID` | none | A second student, if you want one |
| `KYU_RMI_HOST` | `127.0.0.1` | Where clients look for the server |
| `KYU_RMI_PORT` | `1099` | The registry's port |
| `KYU_SERVICE_PORT` | `1100` | The port the grade service listens on |
| `KYU_SERVER_HOSTNAME` | `127.0.0.1` | The address the server gives to clients |
| `KYU_CLIENT_HOSTNAME` | automatic | The address the server uses to call a client back |
| `KYU_TIMEOUT_MS` | `5000` | How long a client waits for a reply, in milliseconds |
| `KYU_NOTIFIER_THREADS` | `20` | How many threads send notifications |
| `KYU_LEASE_SECONDS` | `86400` | How long a subscription lasts, in seconds |
| `KYU_RENEW_SECONDS` | `60` | How often the student program renews it, in seconds |
| `KYU_LOG_FILE` | `logs/*.log` | Where failures are written |

## If something goes wrong

| What you see | What to do |
|--------------|------------|
| `Required environment variable is missing` | Run `set -a; source .env; set +a` in the server terminal, then start the server again |
| `Port already in use` | An old server is probably still running. Find it with `ss -ltnp \| grep -E '1099\|1100'` |
| `Connection refused` | Make sure the server is running and you have the right host and port |
| `Invalid or expired session` | The server was restarted. Close the client, open it and log in again |
| No notification on another computer | Set `KYU_CLIENT_HOSTNAME` and check that computer's firewall |

## How fast is it?

You can run our measurements yourself:

```bash
./tests/performance/run-benchmarks.sh
```

There's more about this in
[tests/performance/README.md](tests/performance/README.md).

## What it doesn't do

It's a course project, so there are limits you should know about:

- Nothing is saved to disk. Restart the server and the marks are gone.
- The connection isn't encrypted, not even the passwords. Only use it on a
  network you trust.
- Any lecturer can change the marks for any unit.
- A student can see a mark as soon as it's entered, even before it's published.
