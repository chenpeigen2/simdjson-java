#!/usr/bin/env python3
"""Generate a deterministic synthetic JSON dataset for parser benchmarks.

Usage: python3 scripts/generate_dataset.py <output.json> [records] [seed]
"""
import argparse
import json
import os
import random


def generate(records: int, seed: int) -> list:
    rng = random.Random(seed)
    cities = ["Beijing", "Shanghai", "Shenzhen", "Hangzhou", "Chengdu",
              "New York", "London", "Tokyo", "Berlin", "Paris"]
    countries = ["CN", "US", "GB", "JP", "DE", "FR"]
    tag_pool = ["java", "kotlin", "json", "simd", "native", "ffm",
                "parser", "benchmark", "fast", "data", "api", "cloud"]
    adjectives = ["quick", "bright", "silent", "steady", "clever", "bold"]

    rows = []
    for i in range(records):
        bio = f"{rng.choice(adjectives)} engineer working on {rng.choice(tag_pool)} tools"
        if i % 17 == 0:
            bio += "\nline2 caf\u00e9 \"quoted\""
        rows.append({
            "id": i,
            "name": f"user_{i}",
            "email": f"user_{i}@example.com",
            "active": (i % 3) != 0,
            "verified": (i % 2) == 0,
            "score": round(rng.uniform(0.0, 100.0), 4),
            "balance": rng.randint(0, 1_000_000_000),
            "tags": [rng.choice(tag_pool) for _ in range(3)],
            "scores": [rng.randint(0, 100) for _ in range(5)],
            "profile": {
                "city": rng.choice(cities),
                "country": rng.choice(countries),
                "visits": rng.randint(1, 10_000),
                "bio": bio,
            },
        })
    return rows


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("output")
    parser.add_argument("records", nargs="?", type=int, default=10_000)
    parser.add_argument("seed", nargs="?", type=int, default=42)
    args = parser.parse_args()

    rows = generate(args.records, args.seed)
    directory = os.path.dirname(args.output)
    if directory:
        os.makedirs(directory, exist_ok=True)
    with open(args.output, "w", encoding="utf-8") as handle:
        json.dump(rows, handle, separators=(",", ":"), ensure_ascii=True)
    size = os.path.getsize(args.output)
    print(f"generated {args.output}: {len(rows)} records, {size} bytes, seed={args.seed}")


if __name__ == "__main__":
    main()
