# Venn Fund Loader

Java Spring boot application command line application that evaluates customer fund load attempts against daily and weekly velocity limits.

## What it does

The program reads one JSON object per line, keeps customer velocity state in an in memory H2 database, and writes one decision per accepted input line.

Business Requirements Implemented:

- no more than $5,000 of accepted loads for a customer per day
- no more than $20,000 of accepted loads for a customer per week
- no more than 3 accepted loads per day
- repeated load IDs for the same customer are ignored after the first occurrence

## Running

The application accepts two optional arguments:

```text
input-file output-file
```

With defaults, it reads `./sample-data/input.txt` and writes `./sample-data/output.txt`. 

Example:

```bash
./mvnw spring-boot:run -Dspring-boot.run.arguments="./sample-data/input.txt ./sample-data/output.txt"
```

## Design

The database contains two tables:
`customer_window` stores the running totals for a customer's current day/week. 
`seen_load` handles the duplicate IDs rule with a composite primary key on `(customer_id, load_id)`.

