#!/usr/bin/env python3
"""把 app/src/test 下的单元测试类按权重贪心均衡分成 N 个分片，供 CI 并行跑单测。

用法:
  unit-test-shards.py --total 3 --shard 2     # 输出第 2 个分片的测试类全限定名（每行一个）
  unit-test-shards.py --total 3 --verify      # 自检：所有测试类恰好被覆盖一次、分片不空
  unit-test-shards.py --total 3 --summary     # 打印各分片类数与权重（调整分片数时看均衡度）

分片规则:
  - 只看 app/src/test/java 下含 @Test 的 .kt 文件；文件名须与文件内顶层类名一致（测试类约定），
    否则直接报错，避免新测试文件悄悄漏跑。
  - 权重 = @Test 数 * 10 + 文件行数 / 40，按权重从大到小贪心放进当前最轻的分片；同权重按类名排序，保证确定性。
  - 结果只依赖仓库当前测试文件，新增/删除测试类无需改 CI 配置。
"""

import argparse
import os
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
TEST_ROOT = ROOT / "app" / "src" / "test" / "java"

PACKAGE_RE = re.compile(r"^package\s+([\w.]+)", re.M)
# 顶层类/对象声明（行首无缩进，允许前导修饰符）
TOP_LEVEL_CLASS_RE = re.compile(
    r"^(?:internal\s+|private\s+|public\s+|open\s+|abstract\s+|data\s+|sealed\s+|enum\s+|inner\s+)*"
    r"(?:class|object)\s+(\w+)",
    re.M,
)
TEST_ANNOTATION_RE = re.compile(r"^[ \t]*@(?:org\.junit\.)?Test\b", re.M)


def collect_tests():
    """返回 {全限定类名: 权重}。"""
    if not TEST_ROOT.is_dir():
        sys.exit(f"测试目录不存在：{TEST_ROOT}")
    tests = {}
    for path in sorted(TEST_ROOT.rglob("*.kt")):
        source = path.read_text(encoding="utf-8")
        test_count = len(TEST_ANNOTATION_RE.findall(source))
        if test_count == 0:
            continue  # 支撑类 / 测试夹具，不含用例
        package_match = PACKAGE_RE.search(source)
        if not package_match:
            sys.exit(f"找不到 package 声明：{path}")
        top_classes = TOP_LEVEL_CLASS_RE.findall(source)
        class_name = path.stem
        if class_name not in top_classes:
            sys.exit(
                f"测试文件 {path.relative_to(ROOT)} 含 @Test，但顶层类名与文件名不一致"
                f"（顶层类：{top_classes or '无'}）；分片按类名过滤，请保持类名与文件名一致"
            )
        fqcn = f"{package_match.group(1)}.{class_name}"
        if fqcn in tests:
            sys.exit(f"重复的测试类名：{fqcn}")
        line_count = source.count("\n") + 1
        weight = test_count * 10 + line_count // 40
        tests[fqcn] = weight
    if not tests:
        sys.exit(f"{TEST_ROOT} 下没有找到任何测试类")
    return tests


def partition(tests, total):
    """按权重贪心把测试类分到 total 个分片，返回 list[list[类名]]（下标 0 为分片 1）。"""
    if total < 1:
        sys.exit("--total 必须 >= 1")
    if total > len(tests):
        sys.exit(f"分片数 {total} 大于测试类数 {len(tests)}，会产生空分片")
    buckets = [[] for _ in range(total)]
    loads = [0] * total
    # 大文件优先落桶；同权重按类名排序，保证结果确定
    for fqcn in sorted(tests, key=lambda name: (-tests[name], name)):
        index = min(range(total), key=lambda i: (loads[i], i))
        buckets[index].append(fqcn)
        loads[index] += tests[fqcn]
    for bucket in buckets:
        bucket.sort()
    return buckets, loads


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--total", type=int, required=True, help="分片总数（CI 的 UNIT_TEST_SHARDS）")
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--shard", type=int, help="输出该分片（1..total）的测试类")
    group.add_argument("--verify", action="store_true", help="校验分片划分不重不漏")
    group.add_argument("--summary", action="store_true", help="打印各分片类数与权重")
    args = parser.parse_args()

    tests = collect_tests()
    buckets, loads = partition(tests, args.total)

    if args.verify:
        seen = {}
        for index, bucket in enumerate(buckets, start=1):
            if not bucket:
                sys.exit(f"分片 {index} 为空")
            for fqcn in bucket:
                if fqcn in seen:
                    sys.exit(f"测试类被重复分到分片 {seen[fqcn]} 和 {index}：{fqcn}")
                seen[fqcn] = index
        missing = set(tests) - set(seen)
        extra = set(seen) - set(tests)
        if missing or extra:
            sys.exit(f"分片覆盖不一致：漏 {sorted(missing)[:5]} 多 {sorted(extra)[:5]}")
        print(f"分片自检通过：{len(tests)} 个测试类，{args.total} 个分片，不重不漏")
        return

    if args.summary:
        for index, (bucket, load) in enumerate(zip(buckets, loads), start=1):
            print(f"shard {index}/{args.total}: {len(bucket)} 个测试类，权重 {load}")
        spread = max(loads) / max(1, min(loads))
        print(f"权重最大/最小：{spread:.2f}x")
        return

    if not 1 <= args.shard <= args.total:
        sys.exit(f"--shard 必须在 1..{args.total} 之间")
    for fqcn in buckets[args.shard - 1]:
        print(fqcn)


if __name__ == "__main__":
    main()