"""Automic Workload Automation (Broadcom, formerly UC4): detected, not parsed."""
import re

ID = "automic"
NAME = "Automic (UC4)"
KIND = "scheduler_automic"
PRIORITY = 10
SUPPORT = "detected"
NOTE = "XML exports (uc-export) are recognised and cited; workflows, jobs and preconditions are not extracted"
SNIFF = re.compile(r"<UC-EXPORT\b")


def parse(lines, rel):
    return {"jobs": [], "gaps": ["Automic export: the kit has no Automic parser, so workflows and their "
                                 "dependencies are not extracted"]}
