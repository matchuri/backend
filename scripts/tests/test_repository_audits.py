"""Exercise backend audit commands with standalone Java source fixtures."""

import os
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
import unittest


SCRIPTS = Path(__file__).resolve().parents[1]
JAVA_PACKAGE = Path("src/main/java/matchuri/backend")


class RepositoryAuditTest(unittest.TestCase):
    def setUp(self):
        checkout = TemporaryDirectory()
        self.addCleanup(checkout.cleanup)
        self.root = Path(checkout.name)

    def write_java(self, path, content):
        source = self.root / JAVA_PACKAGE / path
        source.parent.mkdir(parents=True, exist_ok=True)
        source.write_text(content, encoding="utf-8")

    def run_audit(self, script, expected_status):
        result = subprocess.run(
            [sys.executable, str(SCRIPTS / script), "--root", ".", "--strict"],
            cwd=self.root,
            capture_output=True,
            text=True,
            encoding="utf-8",
            env={**os.environ, "PYTHONIOENCODING": "utf-8"},
        )
        self.assertEqual(result.returncode, expected_status, result.stdout + result.stderr)
        return result.stdout + result.stderr

    def write_api(self, registered_path):
        self.write_java(
            "api/ExampleController.java",
            '@RequestMapping("/api/v1/example")\n'
            "class ExampleController {\n"
            "    @GetMapping\n"
            "    void read() {}\n"
            "}\n",
        )
        self.write_java(
            "global/config/OpenApiConfig.java",
            f'metadata.put(key("{registered_path}", PathItem.HttpMethod.GET), '
            'meta("EX-1", "Example"));\n',
        )

    def test_matching_api_registry(self):
        self.write_api("/api/v1/example")

        report = self.run_audit("audit_api_contract.py", 0)

        self.assertIn("Backend versioned API endpoints: 1", report)
        self.assertIn("OpenAPI operation metadata entries: 1", report)

    def test_api_registry_detects_missing_and_stale_mappings(self):
        self.write_api("/api/v1/old")

        report = self.run_audit("audit_api_contract.py", 1)

        self.assertIn("Backend endpoints missing OpenAPI metadata: 1", report)
        self.assertIn("OpenAPI metadata not found in backend mappings: 1", report)

    def test_valid_jpa_mapping(self):
        self.write_java(
            "domain/Example.java",
            '@Entity\n@Table(name = "examples")\nclass Example {\n'
            "    @Enumerated(EnumType.STRING)\n    private State state;\n"
            '    @ManyToOne\n    @JoinColumn(name = "other_id")\n    private Other other;\n'
            "}\n",
        )

        report = self.run_audit("audit_jpa_schema.py", 0)

        self.assertIn("JPA entities: 1", report)
        self.assertIn("Findings: 0", report)

    def test_jpa_detects_missing_table_and_join_column_and_ordinal_enum(self):
        self.write_java(
            "domain/Example.java",
            "@Entity\nclass Example {\n"
            "    @Enumerated(EnumType.ORDINAL)\n    private State state;\n"
            "    @ManyToOne\n    private Other other;\n"
            "}\n",
        )

        report = self.run_audit("audit_jpa_schema.py", 1)

        self.assertIn("Findings: 3", report)
        for expected in ("@Table(name = ...)", "@JoinColumn(name = ...)", "EnumType.STRING"):
            self.assertIn(expected, report)

    def test_missing_backend_sources_fail_both_audits(self):
        for script, status in (("audit_api_contract.py", 1), ("audit_jpa_schema.py", 2)):
            with self.subTest(script=script):
                self.assertIn("source root", self.run_audit(script, status))
