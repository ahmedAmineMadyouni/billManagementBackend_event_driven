#!/bin/bash

# ========================================
# Bills Management System - Tiered Startup Script
# Starts services in proper order with health checks
# ========================================

set -e  # Exit on error

# Colors
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
PURPLE='\033[0;35m'
NC='\033[0m' # No Color

COMPOSE_FILE="docker-compose-complete.yml"
PROJECT_NAME="bills-management"

# ========================================
# Helper Functions
# ========================================

print_header() {
    echo ""
    echo -e "${BLUE}========================================${NC}"
    echo -e "${BLUE}$1${NC}"
    echo -e "${BLUE}========================================${NC}"
}

print_success() {
    echo -e "${GREEN}✓ $1${NC}"
}

print_warning() {
    echo -e "${YELLOW}⚠ $1${NC}"
}

print_error() {
    echo -e "${RED}✗ $1${NC}"
}

print_info() {
    echo -e "${PURPLE}ℹ $1${NC}"
}

wait_for_health() {
    local service=$1
    local max_wait=$2
    local elapsed=0

    echo -n "Waiting for $service to be healthy..."

    while [ $elapsed -lt $max_wait ]; do
        if docker compose -f $COMPOSE_FILE -p $PROJECT_NAME ps $service | grep -q "healthy"; then
            print_success " Ready! (${elapsed}s)"
            return 0
        fi
        echo -n "."
        sleep 5
        elapsed=$((elapsed + 5))
    done

    print_error " Timeout after ${max_wait}s"
    return 1
}

wait_for_multiple() {
    local services=("$@")
    local max_wait=120

    for service in "${services[@]}"; do
        wait_for_health "$service" "$max_wait" || {
            print_error "Failed to start $service"
            print_info "Check logs: docker compose -f $COMPOSE_FILE -p $PROJECT_NAME logs $service"
            exit 1
        }
    done
}

check_prerequisites() {
    print_header "Checking Prerequisites"

    # Check Docker
    if ! command -v docker &> /dev/null; then
        print_error "Docker is not installed"
        exit 1
    fi
    print_success "Docker is installed"

    # Check Docker Compose
    if ! docker compose version &> /dev/null; then
        print_error "Docker Compose V2 is not installed"
        exit 1
    fi
    print_success "Docker Compose V2 is installed"

    # Check .env file
    if [ ! -f .env ]; then
        print_warning ".env file not found, using defaults from .env.example"
        cp .env.example .env
    fi
    print_success "Environment file configured"

    # Check monitoring configs
    if [ ! -d "monitoring" ]; then
        print_error "monitoring/ directory not found. Please set up monitoring configs first."
        exit 1
    fi
    print_success "Monitoring configuration found"
}

# ========================================
# Tier Deployment Functions
# ========================================

deploy_tier1_databases() {
    print_header "TIER 1: Deploying Databases & Zookeeper"

    # Start all MySQL databases
    print_info "Starting MySQL databases..."
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d \
        mysql-user-db \
        mysql-bill-aggregator-db \
        mysql-notification-db \
        mysql-audit-db \
        mysql-payment-processor-db \
        mysql-bill-sync-db \
        mysql-retry-queue-db \
        mysql-payment-service-db \
        mysql-notification-dispatcher-db \
        mysql-provider-simulator-db

    # Wait for databases
    wait_for_multiple \
        mysql-user-db \
        mysql-bill-aggregator-db \
        mysql-notification-db \
        mysql-audit-db \
        mysql-payment-processor-db

    print_info "Starting Zookeeper..."
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d zookeeper
    wait_for_health zookeeper 60

    print_success "Tier 1 deployment complete!"
}

deploy_tier2_messaging() {
    print_header "TIER 2: Deploying Messaging & Cache Layer"

    print_info "Starting Kafka..."
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d kafka
    wait_for_health kafka 120

    print_info "Starting Redis..."
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d redis
    wait_for_health redis 30

    print_success "Tier 2 deployment complete!"
}

deploy_tier2_monitoring() {
    print_header "TIER 2: Deploying Monitoring Stack"

    print_info "Starting Elasticsearch..."
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d elasticsearch
    wait_for_health elasticsearch 120

    print_info "Starting Logstash..."
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d logstash
    wait_for_health logstash 90

    print_info "Starting Kibana..."
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d kibana
    wait_for_health kibana 120

    print_info "Starting Prometheus..."
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d prometheus
    wait_for_health prometheus 30

    print_info "Starting Grafana..."
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d grafana
    wait_for_health grafana 45

    print_success "Monitoring stack deployment complete!"
}

deploy_tier3_discovery() {
    print_header "TIER 3: Deploying Service Discovery & Simulator"

    print_info "Starting Eureka Server..."
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d eureka-server
    wait_for_health eureka-server 60

    print_info "Starting Provider Simulator..."
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d provider-simulator
    wait_for_health provider-simulator 60

    print_success "Tier 3 deployment complete!"
}

deploy_tier4_core_services() {
    print_header "TIER 4: Deploying Core Services"

    print_info "Starting User Management Service..."
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d user-management-service

    print_info "Starting Bill Aggregator Service..."
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d bill-aggregator-service

    print_info "Starting Payment Service..."
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d payment-service

    print_info "Starting Notification API Service..."
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d notification-api-service

    print_info "Starting Audit Query Service..."
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d audit-query-service

    # Wait for all core services
    wait_for_multiple \
        user-management-service \
        bill-aggregator-service \
        payment-service \
        notification-api-service \
        audit-query-service

    print_success "Tier 4 deployment complete!"
}

deploy_tier5_workers() {
    print_header "TIER 5: Deploying Worker Services"

    print_info "Starting Payment Processor Worker..."
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d payment-processor-worker

    print_info "Starting Bill Sync Worker..."
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d bill-sync-worker

    print_info "Starting Notification Dispatcher Worker..."
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d notification-dispatcher-worker

    print_info "Starting Audit Logger Worker..."
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d audit-logger-worker

    print_info "Starting Retry Handler Worker..."
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d retry-handler-worker

    # Wait for all workers
    wait_for_multiple \
        payment-processor-worker \
        bill-sync-worker \
        notification-dispatcher-worker \
        audit-logger-worker \
        retry-handler-worker

    print_success "Tier 5 deployment complete!"
}

deploy_tier6_gateway() {
    print_header "TIER 6: Deploying API Gateway"

    print_info "Starting API Gateway..."
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d api-gateway
    wait_for_health api-gateway 60

    print_success "Tier 6 deployment complete!"
}

# ========================================
# Main Deployment Function
# ========================================

deploy_all() {
    print_header "Bills Management System - Complete Deployment"
    print_info "Starting tiered deployment..."
    echo ""

    check_prerequisites

    # Build all images first
    print_header "Building Docker Images"
    print_info "This may take 10-15 minutes..."
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME build --parallel
    print_success "All images built successfully!"

    # Deploy in tiers
    deploy_tier1_databases
    sleep 5

    deploy_tier2_messaging
    deploy_tier2_monitoring
    sleep 5

    deploy_tier3_discovery
    sleep 5

    deploy_tier4_core_services
    sleep 5

    deploy_tier5_workers
    sleep 5

    deploy_tier6_gateway

    # Final summary
    print_header "Deployment Complete! 🎉"
    echo ""
    echo -e "${GREEN}All services are running!${NC}"
    echo ""
    echo -e "${BLUE}Service URLs:${NC}"
    echo ""
    echo "  🌐  API Gateway:          http://localhost:8100"
    echo "  👤  User Management:      http://localhost:8081"
    echo "  📄  Bill Aggregator:      http://localhost:8400"
    echo "  💰  Payment Service:      http://localhost:8090"
    echo "  🔔  Notification API:     http://localhost:8083"
    echo "  📊  Audit Query:          http://localhost:8084"
    echo ""
    echo -e "${BLUE}Worker Services:${NC}"
    echo ""
    echo "  ⚙️   Payment Processor:    http://localhost:8085"
    echo "  🔄  Bill Sync:            http://localhost:8088"
    echo "  📮  Notification Dispatch: http://localhost:8086"
    echo "  📝  Audit Logger:         http://localhost:8087"
    echo "  🔁  Retry Handler:        http://localhost:8089"
    echo ""
    echo -e "${BLUE}Infrastructure:${NC}"
    echo ""
    echo "  🔍  Eureka Dashboard:     http://localhost:8761"
    echo "  🎭  Provider Simulator:   http://localhost:9000"
    echo "  📊  Kibana:               http://localhost:5601"
    echo "  📈  Grafana:              http://localhost:3000 (admin/admin123)"
    echo "  🔍  Prometheus:           http://localhost:9090"
    echo "  💾  Elasticsearch:        http://localhost:9200"
    echo ""
    echo -e "${YELLOW}Next Steps:${NC}"
    echo "  1. Check all services: ./startup.sh status"
    echo "  2. View logs: ./startup.sh logs <service-name>"
    echo "  3. Test API: curl http://localhost:8100/actuator/health"
    echo "  4. Configure Kibana index patterns"
    echo "  5. Import Grafana dashboards"
    echo ""
}

# ========================================
# Other Commands
# ========================================

stop_all() {
    print_header "Stopping All Services"
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME down
    print_success "All services stopped"
}

restart_all() {
    print_header "Restarting All Services"
    stop_all
    sleep 5
    deploy_all
}

show_status() {
    print_header "Service Status"
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME ps

    echo ""
    print_header "Resource Usage"
    docker stats --no-stream --format "table {{.Name}}\t{{.CPUPerc}}\t{{.MemUsage}}\t{{.NetIO}}" \
        $(docker compose -f $COMPOSE_FILE -p $PROJECT_NAME ps -q)
}

show_logs() {
    local service=$1
    if [ -z "$service" ]; then
        print_header "Available Services"
        docker compose -f $COMPOSE_FILE -p $PROJECT_NAME ps --services
        echo ""
        echo "Usage: $0 logs <service-name>"
    else
        print_header "Logs for $service"
        docker compose -f $COMPOSE_FILE -p $PROJECT_NAME logs -f --tail=100 "$service"
    fi
}

health_check() {
    print_header "Health Check - All Services"

    services=(
        "user-management-service:8081"
        "bill-aggregator-service:8400"
        "payment-service:8090"
        "notification-api-service:8083"
        "audit-query-service:8084"
        "payment-processor-worker:8085"
        "bill-sync-worker:8088"
        "notification-dispatcher-worker:8086"
        "audit-logger-worker:8087"
        "retry-handler-worker:8089"
        "api-gateway:8100"
        "eureka-server:8761"
        "provider-simulator:9000"
    )

    for service_config in "${services[@]}"; do
        IFS=':' read -r service port <<< "$service_config"
        echo -n "Checking $service... "

        if curl -sf "http://localhost:$port/actuator/health" > /dev/null 2>&1; then
            print_success "healthy"
        else
            print_error "unhealthy"
        fi
    done
}

rebuild_service() {
    local service=$1
    if [ -z "$service" ]; then
        print_error "Please specify a service name"
        echo "Usage: $0 rebuild <service-name>"
        exit 1
    fi

    print_header "Rebuilding $service"
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME build "$service"
    docker compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d "$service"
    print_success "$service rebuilt and restarted"
}

show_help() {
    cat << EOF
Bills Management System - Startup Script

Usage: $0 [command] [options]

Commands:
  start              Start all services in proper order (tiered deployment)
  stop               Stop all services
  restart            Restart all services
  status             Show status of all services
  health             Check health of all services
  logs <service>     Show logs for a specific service
  rebuild <service>  Rebuild and restart a specific service
  help               Show this help message

Examples:
  $0 start                          # Start everything
  $0 logs api-gateway              # View API Gateway logs
  $0 rebuild user-management-service  # Rebuild single service
  $0 health                        # Check all health endpoints

Service Names:
  Infrastructure:
    - eureka-server
    - provider-simulator

  Core Services:
    - user-management-service
    - bill-aggregator-service
    - payment-service
    - notification-api-service
    - audit-query-service

  Workers:
    - payment-processor-worker
    - bill-sync-worker
    - notification-dispatcher-worker
    - audit-logger-worker
    - retry-handler-worker

  Gateway:
    - api-gateway

EOF
}

# ========================================
# Main Script
# ========================================

case "$1" in
    start)
        deploy_all
        ;;
    stop)
        stop_all
        ;;
    restart)
        restart_all
        ;;
    status)
        show_status
        ;;
    logs)
        show_logs "$2"
        ;;
    health)
        health_check
        ;;
    rebuild)
        rebuild_service "$2"
        ;;
    help|--help|-h|"")
        show_help
        ;;
    *)
        print_error "Unknown command: $1"
        echo ""
        show_help
        exit 1
        ;;
esac