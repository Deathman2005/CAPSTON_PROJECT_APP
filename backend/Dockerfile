FROM python:3.12-slim

WORKDIR /app

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PYTHONPATH=/app

# Install minimal runtime dependencies and curl for healthchecks
RUN apt-get update && apt-get install -y --no-install-recommends \
    curl \
    && rm -rf /var/lib/apt/lists/*

# Create non-root system user and group (CIS Docker Benchmark)
RUN groupadd -g 10001 smsshield && \
    useradd -u 10001 -g smsshield -s /sbin/nologin -M -d /app smsshield

# Install Python dependencies
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

# Copy application source
COPY . .

# Ensure non-root ownership of app directory
RUN chown -R smsshield:smsshield /app

# Switch to non-root user
USER smsshield:smsshield

EXPOSE 8000

HEALTHCHECK --interval=15s --timeout=5s --start-period=10s --retries=3 \
    CMD sh -c "curl -f http://localhost:\${PORT:-8000}/api/v1/health || exit 1"

CMD sh -c "alembic upgrade head && uvicorn app.main:app --host 0.0.0.0 --port \${PORT:-8000} --workers \${WEB_CONCURRENCY:-1}"
