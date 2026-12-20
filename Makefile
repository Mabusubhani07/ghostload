.PHONY: setup build test integration-test dev run-lab verify stop clean

MVN := $(shell command -v mvn 2> /dev/null || echo "./.tools/apache-maven-3.9.9/bin/mvn")

setup:
	@echo "Checking Java, Node, and Maven..."
	@java -version
	@node -v
	@npm -v
	@cd apps/web-console && npm install

build:
	$(MVN) -B -DskipTests package
	cd apps/web-console && npm run build

test:
	$(MVN) -B test
	@if command -v python3 >/dev/null 2>&1; then python3 -m unittest discover -s sdk/python -p "test_*.py" -v; fi
	@node --test sdk/nodejs/index.test.mjs
	@if command -v go >/dev/null 2>&1; then (cd agents/go-agent && go test -v ./...) && (cd sdk/go && go test -v ./...); fi
	cd apps/web-console && npm run typecheck

integration-test:
	$(MVN) -B verify

dev:
	@echo "Starting GHOSTLOAD Control Plane (:8080) and Web Console (:3000)..."
	@echo "Run 'make run-lab' in another terminal for the instrumented sample workload app (:8091)."
	$(MVN) -pl services/control-plane spring-boot:run -Dspring-boot.run.profiles=local &
	cd apps/web-console && npm run dev

run-lab:
	$(MVN) -pl workload-lab/sample-java-app spring-boot:run

verify: test
	@echo "All automated checks completed."

stop:
	@echo "Use scripts/ghostload.ps1 stop on Windows or pkill on POSIX."

clean:
	$(MVN) -B clean
	rm -rf apps/web-console/.next .ghostload-data
