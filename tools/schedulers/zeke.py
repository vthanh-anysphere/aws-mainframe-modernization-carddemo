"""Zeke (ASG / Rocket Software): detected, not parsed."""
import re

ID = "zeke"
NAME = "Zeke"
KIND = "scheduler_zeke"
PRIORITY = 70
SUPPORT = "detected"
NOTE = "event definition exports are recognised and cited; events, WHEN conditions and calendars are not extracted"
SNIFF = re.compile(r"\A(?=[\s\S]*\bZEKE\b)(?=[\s\S]*\bEVENT\b)")
JCL_MARKERS = [(re.compile(r"\bPGM=ZEKESET\b"), "Zeke variable step (ZEKESET)")]


def parse(lines, rel):
    return {"jobs": [], "gaps": ["Zeke export: the kit has no Zeke parser, so events and WHEN conditions are not "
                                 "extracted"]}
