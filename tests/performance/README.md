# How fast is it?

If you want to run our measurements yourself, close your other programs first so
they don't skew the numbers. Then, from the project folder, run:

```bash
./tests/performance/run-benchmarks.sh
```

Give it about five minutes. You'll need `taskset` installed. The script also
wipes `target/`, so run `mvn clean package` again when it's done.

## What we measured

The brief asks for two things: the worker-thread test, and a comparison of local
and remote calls. We measured the rest to back up our calculations for questions
2.2 and 4.4.

| What we tested | How we did it | Samples |
|----------------|---------------|---------|
| 1, 2, 4, 8 and 16 worker threads | A remote object made just for testing, kept on one CPU core. Each request keeps the CPU busy for 4 ms, then waits 6 ms. We used 32 clients, with both local and RMI calls | 1000 each, after 200 to warm up |
| A local call | Calling `getMark` directly, with no network | 100,000 |
| Logging in | `login` followed by `logout` over RMI | 30 |
| Reading and submitting | `getMark` and `submitMark` over RMI, from one client | 3000 and 1000 |
| Notification delay | The time from publishing until the student gets the callback | 300 |
| Many clients at once | `getMark` from 1, 5, 10, 25 and 50 threads | 10,000 |
| Three calls | Made one after another, then all at the same time | 2000 |
| Notifying 2000 students | Each callback takes 50 ms. We tried 1 thread, then 20 | 1 |
| What the server uses | Memory and CPU time after all that work | - |

## Where the results are

Everything lands in the `results/` folder:

- `results.csv` has the numbers.
- `environment.txt` describes the computer they came from.
- The `.svg` files are the graphs.

## Before you read too much into them

We ran everything on a single computer, so no real network was involved. The
program making the requests was also competing with the server for that same
machine. And we only ran each test once, so expect your numbers to differ a bit
from ours.
