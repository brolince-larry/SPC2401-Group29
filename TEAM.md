# Team charter

**Course:** SPC 2401 Distributed Operating Systems, Kirinyaga University
**Group name:** Group29
**Repository:** SPC2401-Group29 (add `ewairi` as a collaborator)

## Members and roles



| # | Name | Registration number | Role | GitHub username | Code area | Report sections | Reviews |
|---|------|---------------------|------|-----------------|-----------|-----------------|---------|
| 1 | Hillary Brollince | CT101/G/19675/23 | Team lead, RMI developer | brolince-larry | RMI core (6.1): interfaces, model, server | 1; class diagram | Simon Wachira's pull requests |
| 2 | Simon Wachira | CT101/G/19861/23 | Notification developer | Wachira-Smn | Notification (6.2): leases, student client | 2 | Nicodemus Koech's pull requests |
| 3 | Nicodemus Koech | CT101/G/18934/23 | Concurrency developer | Nicodemuskoech22 | Concurrency (6.3): mark store, notifier pool | 4; 7.4 performance | Nancy Karugi's pull requests |
| 4 | Nancy Karugi | CT101/G/19562/23 | Fault-handling developer | Nancy305-crypto | Fault handling (6.4): timeout, retry, request IDs, logs | 3; 7.3 failure tests | John Nganga's pull requests |
| 5 | John Nganga | CT101/G/20800/23 | Test and documentation lead | John919-hub | Quality (6.5): tests, configuration, README | 5; 7.1, 7.2, 7.5 | Hillary Brollince's pull requests |

## Working rules

- Nobody pushes to `master`. Work on a branch such as `feature/notification` and
  merge through a pull request that another member reviews.
- Small commits with meaningful messages. No compiled files, no passwords.
- Open a GitHub issue for each task.
- Every member has commits and at least one reviewed pull request.

## Contributions

**Hillary Brollince (team lead)**
Hillary keeps the group on track and looks after the heart of the system: the
RMI interfaces, the data classes and the server that clients connect to. In the
report, Hillary handles Section 1 and the class diagram, and reviews Simon's pull
requests.

**Simon Wachira (notifications)**
Simon's job is making sure students hear about their marks. That covers the
student client, subscribing and unsubscribing, and the leases that expire when a
client stops renewing them. Simon writes Section 2 and reviews Nicodemus's pull
requests.

**Nicodemus Koech (concurrency)**
Nicodemus deals with what happens when many things go on at once. His part is
the mark store, which has to stay correct under simultaneous updates, and the
pool of threads that sends notifications. He also writes Section 4 and the
performance results (7.4), and reviews Nancy's pull requests.

**Nancy Karugi (fault handling)**
Nancy plans for things going wrong. Her area is timeouts, retries, the request
IDs that stop a resent submission being applied twice, and the failure logs.
She writes Section 3 and the failure tests (7.3), and reviews John's pull
requests.

**John Nganga (testing and documentation)**
John checks that the system does what we say it does and that someone else can
run it. He looks after the tests, the configuration and the README, writes
Section 5 and Sections 7.1, 7.2 and 7.5, and reviews Hillary's pull requests.

