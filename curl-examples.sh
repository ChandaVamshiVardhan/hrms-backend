#!/bin/bash

# HRMS Backend - API Testing Examples
# Run these commands to test all endpoints

BASE_URL="http://localhost:8080/api"

echo "=== 1. CLOCK IN ==="
curl -X POST $BASE_URL/attendance/clock-in \
  -H "Content-Type: application/json" \
  -d '{"workerId": 1, "siteId": 1}' \
  | jq .

echo -e "\n=== 2. GET ACTIVE WORKERS (Real-time from Redis) ==="
curl -X GET $BASE_URL/attendance/active \
  | jq .

echo -e "\n=== 3. CLOCK OUT ==="
curl -X POST $BASE_URL/attendance/clock-out \
  -H "Content-Type: application/json" \
  -d '{"workerId": 1}' \
  | jq .

echo -e "\n=== 4. GET ATTENDANCE HISTORY ==="
# Adjust dates as needed
curl -X GET "$BASE_URL/attendance/log?workerId=1&from=2026-05-01T00:00:00&to=2026-05-31T23:59:59&page=0&size=20" \
  | jq .

echo -e "\n=== 5. GET OVERTIME SUMMARY ==="
curl -X GET "$BASE_URL/overtime/summary/1?month=2026-05" \
  | jq .

echo -e "\n=== 6. SETTLE OVERTIME ==="
curl -X POST "$BASE_URL/overtime/settle/1?month=2026-04" \
  -H "Content-Type: application/json" \
  | jq .

echo -e "\n=== ERROR CASES ==="

echo -e "\n=== Error: Duplicate Clock-In ==="
curl -X POST $BASE_URL/attendance/clock-in \
  -H "Content-Type: application/json" \
  -d '{"workerId": 1, "siteId": 1}' \
  | jq .

echo -e "\n=== Error: Worker Not Found ==="
curl -X POST $BASE_URL/attendance/clock-in \
  -H "Content-Type: application/json" \
  -d '{"workerId": 99999, "siteId": 1}' \
  | jq .

echo -e "\n=== Error: Cannot Settle Current Month ==="
curl -X POST "$BASE_URL/overtime/settle/1?month=2026-05" \
  -H "Content-Type: application/json" \
  | jq .

echo -e "\n=== Testing Complete ===" 
