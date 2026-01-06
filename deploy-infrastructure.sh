#!/bin/bash

# ========================================
# Bills Management System - Infrastructure Deployment Script
# ========================================
# This script automates the deployment of the entire monitoring and logging infrastructure
#
# Usage: ./deploy-infrastructure.sh [start|stop|restart|status|logs]
#
# Author: Bills Management DevOps Team
# Version: 1.0.0
# ========================================

set -e  # Exit on error

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

# Configuration
COMPOSE_FILE="docker-compose-infrastructure.yml"
PROJECT_NAME="bills-management"

# ========================================
# Helper Functions
# ========================================

print_header() {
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

check_docker() {
    if ! command -v docker &> /dev/null; then
        print_error "Docker is not installed. Please install Docker first."
        exit 1
    fi

    if ! command -v docker-compose &> /dev/null; then
        print_error "Docker Compose is not installed. Please install Docker Compose first."
        exit 1
    fi

    print_success "Docker and Docker Compose are installed"
}

check_resources() {
    print_header "Checking System Resources"

    # Check available memory
    total_mem=$(free -g | awk '/^Mem:/{print $2}')
    if [ "$total_mem" -lt 8 ]; then
        print_warning "Available memory is less than 8GB. Recommended: 16GB+"
    else
        print_success "Available memory: ${total_mem}GB"
    fi

    # Check available disk space
    available_space=$(df -h . | awk 'NR==2 {print $4}')
    print_success "Available disk space: $available_space"
}

wait_for_service() {
    local service=$1
    local max_attempts=$2
    local attempt=1

    echo -n "Waiting for $service to be healthy..."

    while [ $attempt -le $max_attempts ]; do
        if docker-compose -f $COMPOSE_FILE -p $PROJECT_NAME ps $service | grep -q "healthy\|Up"; then
            print_success " $service is ready!"
            return 0
        fi
        echo -n "."
        sleep 5
        attempt=$((attempt + 1))
    done

    print_error " $service failed to become healthy after $max_attempts attempts"
    return 1
}

# ========================================
# Deployment Functions
# ========================================

start_infrastructure() {
    print_header "Starting Bills Management Infrastructure"

    check_docker
    check_resources

    # Step 1: Start Databases
    print_header "Step 1/5: Starting MySQL Databases"
    docker-compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d \
        mysql-user-db \
        mysql-bill-aggregator-db \
        mysql-notification-api-db \
        mysql-audit-db \
        mysql-payment-processor-db \
        mysql-bill-sync-db \
        mysql-retry-queue-db \
        mysql-payment-service-db \
        mysql-notification-dispatcher-db \
        mysql-provider-simulator-db

    print_success "Database containers started"
    sleep 10

    # Step 2: Start Kafka Infrastructure
    print_header "Step 2/5: Starting Kafka & Zookeeper"
    docker-compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d zookeeper
    wait_for_service zookeeper 12

    docker-compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d kafka
    wait_for_service kafka 12

    docker-compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d kafka-ui
    print_success "Kafka infrastructure started"

    # Step 3: Start Redis
    print_header "Step 3/5: Starting Redis"
    docker-compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d redis
    wait_for_service redis 6
    print_success "Redis started"

    # Step 4: Start ELK Stack
    print_header "Step 4/5: Starting ELK Stack"

    print_warning "Starting Elasticsearch (this may take a minute)..."
    docker-compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d elasticsearch
    wait_for_service elasticsearch 24

    print_warning "Starting Logstash..."
    docker-compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d logstash
    wait_for_service logstash 12

    print_warning "Starting Kibana..."
    docker-compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d kibana
    wait_for_service kibana 18

    print_success "ELK Stack started"

    # Step 5: Start Monitoring Stack
    print_header "Step 5/5: Starting Monitoring Stack"
    docker-compose -f $COMPOSE_FILE -p $PROJECT_NAME up -d \
        prometheus \
        alertmanager \
        grafana \
        node-exporter \
        cadvisor

    sleep 5
    print_success "Monitoring stack started"

    # Summary
    print_header "Deployment Complete!"
    echo ""
    echo -e "${GREEN}Access the following services:${NC}"
    echo ""
    echo -e "  📊 ${BLUE}Kibana (Logs):${NC}        http://localhost:5601"
    echo -e "  📈 ${BLUE}Grafana (Metrics):${NC}    http://localhost:3000  (admin/admin123)"
    echo -e "  🔍 ${BLUE}Prometheus:${NC}           http://localhost:9090"
    echo -e "  🚨 ${BLUE}Alertmanager:${NC}         http://localhost:9093"
    echo -e "  🔧 ${BLUE}Kafka UI:${NC}             http://localhost:8080"
    echo -e "  💾 ${BLUE}Elasticsearch:${NC}        http://localhost:9200"
    echo ""
    echo -e "${YELLOW}Next steps:${NC}"
    echo "  1. Start your microservices"
    echo "  2. Check logs in Kibana"
    echo "  3. View metrics in Grafana"
    echo "  4. Configure alerts in Alertmanager"
    echo ""
}

stop_infrastructure() {
    print_header "Stopping Bills Management Infrastructure"

    docker-compose -f $COMPOSE_FILE -p $PROJECT_NAME down

    print_success "All services stopped"
}

restart_infrastructure() {
    print_header "Restarting Bills Management Infrastructure"

    stop_infrastructure
    sleep 5
    start_infrastructure
}

show_status() {
    print_header "Infrastructure Status"

    docker-compose -f $COMPOSE_FILE -p $PROJECT_NAME ps

    echo ""
    print_header "Resource Usage"
    docker stats --no-stream --format "table {{.Name}}\t{{.CPUPerc}}\t{{.MemUsage}}" \
        $(docker-compose -f $COMPOSE_FILE -p $PROJECT_NAME ps -q)
}

show_logs() {
    local service=$1

    if [ -z "$service" ]; then
        print_header "Available Services"
        docker-compose -f $COMPOSE_FILE -p $PROJECT_NAME ps --services
        echo ""
        echo "Usage: $0 logs <service-name>"
    else
        print_header "Logs for $service"
        docker-compose -f $COMPOSE_FILE -p $PROJECT_NAME logs -f --tail=100 $service
    fi
}

cleanup_volumes() {
    print_warning "This will remove all data volumes. Are you sure? (yes/no)"
    read -r response

    if [ "$response" = "yes" ]; then
        print_header "Cleaning Up Volumes"
        docker-compose -f $COMPOSE_FILE -p $PROJECT_NAME down -v
        print_success "All volumes removed"
    else
        print_warning "Cleanup cancelled"
    fi
}

health_check() {
    print_header "Infrastructure Health Check"

    services=(
        "elasticsearch:9200:/_cluster/health"
        "kibana:5601:/api/status"
        "prometheus:9090:/-/healthy"
        "grafana:3000:/api/health"
    )

    for service_config in "${services[@]}"; do
        IFS=':' read -r service port endpoint <<< "$service_config"

        echo -n "Checking $service... "
        if curl -s -f "http://localhost:$port$endpoint" > /dev/null 2>&1; then
            print_success "healthy"
        else
            print_error "unhealthy"
        fi
    done
}

show_help() {
    echo "Bills Management Infrastructure Deployment Script"
    echo ""
    echo "Usage: $0 [command]"
    echo ""
    echo "Commands:"
    echo "  start       Start all infrastructure services"
    echo "  stop        Stop all infrastructure services"
    echo "  restart     Restart all infrastructure services"
    echo "  status      Show status of all services"
    echo "  logs        Show logs for a service"
    echo "  health      Check health of all services"
    echo "  cleanup     Remove all data volumes (WARNING: destructive)"
    echo "  help        Show this help message"
    echo ""
}

# ========================================
# Main Script
# ========================================

case "$1" in
    start)
        start_infrastructure
        ;;
    stop)
        stop_infrastructure
        ;;
    restart)
        restart_infrastructure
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
    cleanup)
        cleanup_volumes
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