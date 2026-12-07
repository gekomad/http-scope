
import json
import os
import uuid
import time
from datetime import datetime, timezone

from fastapi import FastAPI, Request, HTTPException
from kafka import KafkaProducer
from kafka.errors import KafkaError

app = FastAPI(title="HttpScope HTTP Collector")

TOPIC = os.getenv("TOPIC") or "httpscope_local_log"
KAFKA_SERVER = "kafka:9092"

producer = None


@app.on_event("startup")
def startup():
    global producer

    producer = KafkaProducer(
        bootstrap_servers=KAFKA_SERVER,
        key_serializer=lambda k: k.encode("utf-8"),
        value_serializer=lambda v: json.dumps(v).encode("utf-8"),
        retries=5
    )

    # Attende che Kafka sia disponibile
    for attempt in range(30):
        try:
            producer.partitions_for(TOPIC)
            print("Connected to Kafka")
            return
        except KafkaError:
            time.sleep(2)

    raise RuntimeError("Kafka not available")


@app.on_event("shutdown")
def shutdown():
    if producer:
        producer.flush()
        producer.close()


@app.post("/log")
async def log_request(request: Request):
    body = await request.body()

    if len(body) > 1024 * 1024:
        raise HTTPException(413, "Request body too large")

    try:
        event = json.loads(body)
    except (json.JSONDecodeError, UnicodeDecodeError):
        raise HTTPException(400, "Request body must be valid JSON")

    try:
        key = str(uuid.uuid4())

        future = producer.send(
            TOPIC,
            key=key,
            value=event
        )

        metadata = future.get(timeout=10)

        return {
            "status": "published",
            "key": key,
            "topic": metadata.topic,
            "partition": metadata.partition,
            "offset": metadata.offset
        }

    except Exception as e:
        raise HTTPException(503, f"Kafka error: {str(e)}")
