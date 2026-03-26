import os
import shutil
import sys
from concurrent.futures import ThreadPoolExecutor, as_completed
from dataclasses import dataclass
from datetime import datetime
from pathlib import Path
from typing import List, Optional, Sequence, Tuple


@dataclass(frozen=True)
class EmptyFolder:
    path: Path


def _now_stamp() -> str:
    return datetime.now().strftime("%Y%m%d_%H%M%S")


def _log_line(fp, line: str) -> None:
    fp.write(line + "\n")
    fp.flush()


def _is_probably_system_dir(p: Path) -> bool:
    # 常见系统/隐藏目录：尽量别扫它们，避免权限/性能灾难
    lowered = str(p).lower().rstrip("\\/")
    deny_exact = {
        r"d:\$recycle.bin",
        r"e:\$recycle.bin",
        r"d:\system volume information",
        r"e:\system volume information",
        r"d:\recovery",
        r"e:\recovery",
        r"d:\msocache",
        r"e:\msocache",
    }
    if lowered in deny_exact:
        return True
    # Windows 盘根下可能出现的目录
    deny_names = {"$recycle.bin", "system volume information", "recovery", "msocache"}
    return p.name.lower() in deny_names


def _walk_top_level_roots(drives: Sequence[Path]) -> List[Path]:
    roots: List[Path] = []
    for d in drives:
        if not d.exists():
            continue
        roots.append(d)
    return roots


def _safe_listdir(p: Path) -> Optional[List[os.DirEntry]]:
    try:
        with os.scandir(p) as it:
            return list(it)
    except (PermissionError, FileNotFoundError, OSError):
        return None


def _find_empty_folders_under_root(root: Path, *, follow_symlinks: bool = False) -> List[EmptyFolder]:
    """
    用 bottom-up 遍历判断空目录（目录内没有文件且所有子目录最终也为空）。
    为了性能：用 os.walk(topdown=False)（底向上），同时尽量跳过系统目录。
    """
    empties: List[EmptyFolder] = []

    # os.walk 在 Windows 上对权限敏感，遇到异常可能直接中断，所以用 onerror 忽略
    def _onerror(_err):
        return

    for dirpath, dirnames, filenames in os.walk(root, topdown=False, onerror=_onerror, followlinks=follow_symlinks):
        p = Path(dirpath)
        if _is_probably_system_dir(p):
            continue

        # 快速判断：有文件 => 非空
        if filenames:
            continue

        # 没有文件，再看子目录是否都“最终为空”
        # 用一次 scandir 判断目录中是否还有任何条目（有些情况下 os.walk 给的列表不完整/已变化）
        entries = _safe_listdir(p)
        if entries is None:
            continue

        has_any = False
        for e in entries:
            try:
                if e.is_file(follow_symlinks=follow_symlinks):
                    has_any = True
                    break
                if e.is_dir(follow_symlinks=follow_symlinks):
                    # 如果子目录里有残留（例如权限导致 walk 没进去），这里会挡住
                    # 但这里只判断“是否有任何子目录”，不代表非空；空目录允许
                    # 继续判断：如果子目录存在但它不为空，这里无法直接知道，所以用二次检查：
                    # 只要目录里存在任何条目（哪怕是空子目录），目录仍然不算空？
                    # 这里按用户直觉：目录里只有空子目录也算“可清理”（先清子再清父）。
                    # 因此这里不直接判 has_any=True。
                    continue
                # 其他类型（链接、设备等）当作非空，避免误处理
                has_any = True
                break
            except OSError:
                has_any = True
                break

        if has_any:
            continue

        # 还需要确认：目录里是否只有子目录，并且它们都空（按 bottom-up，子空目录会先加入列表）
        # 最稳妥方式：再扫描一次，只要存在任何条目就不空；但这会导致父目录永远不被视为空（因为有子目录条目）
        # 所以我们采用“递归清理”的定义：如果目录里只有子目录，并且这些子目录都在 empties 集合里，则父目录也空。
        # 用一个集合加速判断：在外层统一做会更快，但这里局部先收集，后续再做二次过滤。
        empties.append(EmptyFolder(path=p))

    return empties


def _filter_true_empties(candidates: List[EmptyFolder], *, follow_symlinks: bool = False) -> List[EmptyFolder]:
    """
    候选空目录来自 bottom-up，但为了更安全：
    - 最终执行前再确认一次“当前确实为空”（考虑目录变化/并发写入）
    空的定义：
    - 目录中没有任何文件
    - 若有子目录，则这些子目录也必须为空（通过递归检查）
    """
    def is_empty_now(p: Path) -> bool:
        entries = _safe_listdir(p)
        if entries is None:
            return False
        for e in entries:
            try:
                if e.is_file(follow_symlinks=follow_symlinks):
                    return False
                if e.is_dir(follow_symlinks=follow_symlinks):
                    if not is_empty_now(Path(e.path)):
                        return False
                else:
                    return False
            except OSError:
                return False
        return True

    out: List[EmptyFolder] = []
    for c in candidates:
        if is_empty_now(c.path):
            out.append(c)
    # 为了“先子后父”的执行顺序，按路径深度降序排序
    out.sort(key=lambda x: len(str(x.path)), reverse=True)
    return out


def _move_folder(src: Path, dest_root: Path) -> Tuple[bool, str]:
    try:
        dest_root.mkdir(parents=True, exist_ok=True)
        # 避免同名冲突：保留原盘符+路径结构
        # e.g. D:\a\b -> <dest_root>\D\a\b
        drive = src.drive.replace(":", "")
        rel = src.as_posix().replace("\\", "/")
        # rel 可能包含盘符，统一重建相对结构
        # Windows: "D:\\a\\b" -> ["D:", "a", "b"]
        parts = src.parts
        rel_parts = parts[1:] if parts and parts[0].endswith(":\\") else parts
        dest = dest_root / drive / Path(*rel_parts)
        dest.parent.mkdir(parents=True, exist_ok=True)
        if dest.exists():
            # 追加时间戳防冲突
            dest = dest.with_name(dest.name + f"__{_now_stamp()}")
        shutil.move(str(src), str(dest))
        return True, f"移动 -> {dest}"
    except Exception as e:
        return False, f"移动失败: {e}"


def _delete_folder(p: Path) -> Tuple[bool, str]:
    try:
        p.rmdir()  # 只删除空目录
        return True, "删除"
    except Exception as e:
        return False, f"删除失败: {e}"


def _human_choice(prompt: str, options: Sequence[str], default: str) -> str:
    opt_set = {o.lower() for o in options}
    d = default.lower()
    while True:
        s = input(f"{prompt} ({'/'.join(options)}) 默认[{default}]: ").strip().lower()
        if not s:
            return d
        if s in opt_set:
            return s
        print("输入无效，请重试。")


def main() -> int:
    # 尽量让控制台中文不乱码（Windows Terminal / PowerShell 通常没问题；此处做兜底）
    try:
        if hasattr(sys.stdout, "reconfigure"):
            sys.stdout.reconfigure(encoding="utf-8", errors="replace")
        if hasattr(sys.stderr, "reconfigure"):
            sys.stderr.reconfigure(encoding="utf-8", errors="replace")
    except Exception:
        pass

    print("空文件夹整理脚本（D盘/E盘）")
    print("说明：默认先扫描并输出清单，再选择是否执行删除或移动。")
    print()

    drives = [Path(r"D:\\"), Path(r"E:\\")]
    roots = _walk_top_level_roots(drives)
    if not roots:
        print("未检测到 D: 或 E:，退出。")
        return 2

    follow = _human_choice("是否跟随符号链接/联接点（不推荐）？", ["y", "n"], "n") == "y"
    mode = _human_choice("处理方式", ["preview", "delete", "move"], "preview")

    archive_root: Optional[Path] = None
    if mode == "move":
        default_archive = Path(r"E:\_empty_folders_archive") if Path(r"E:\\").exists() else Path(r"D:\_empty_folders_archive")
        s = input(f"请输入归档目录（空=默认 {default_archive}）: ").strip()
        archive_root = Path(s) if s else default_archive

    stamp = _now_stamp()
    log_path = Path.cwd() / f"empty_folders_{stamp}.log"
    csv_path = Path.cwd() / f"empty_folders_{stamp}.csv"

    with open(log_path, "w", encoding="utf-8") as log_fp:
        _log_line(log_fp, f"[{stamp}] roots={', '.join(map(str, roots))} mode={mode} follow_symlinks={follow}")
        print(f"日志将写入: {log_path}")
        print(f"清单将写入: {csv_path}")
        print()

        # 为了速度：按“盘根下的一级目录”并行扫；盘根本身也扫一遍（但最后才处理）
        scan_targets: List[Path] = []
        for r in roots:
            entries = _safe_listdir(r) or []
            for e in entries:
                try:
                    if e.is_dir(follow_symlinks=follow):
                        p = Path(e.path)
                        if _is_probably_system_dir(p):
                            continue
                        scan_targets.append(p)
                except OSError:
                    continue
            scan_targets.append(r)  # 盘根最后也纳入

        print(f"开始扫描（目标 {len(scan_targets)} 个，可能需要一些时间）...")
        _log_line(log_fp, f"scan_targets={len(scan_targets)}")

        candidates: List[EmptyFolder] = []
        max_workers = min(16, (os.cpu_count() or 8) * 2)
        with ThreadPoolExecutor(max_workers=max_workers) as ex:
            futs = {ex.submit(_find_empty_folders_under_root, t, follow_symlinks=follow): t for t in scan_targets}
            done = 0
            for fut in as_completed(futs):
                t = futs[fut]
                try:
                    part = fut.result()
                    candidates.extend(part)
                    _log_line(log_fp, f"scanned={t} candidates_added={len(part)}")
                except Exception as e:
                    _log_line(log_fp, f"scanned={t} error={e}")
                done += 1
                if done % 10 == 0 or done == len(futs):
                    print(f"进度: {done}/{len(futs)}")

        print(f"候选空目录数: {len(candidates)}，正在做最终确认（更慢但更安全）...")
        true_empties = _filter_true_empties(candidates, follow_symlinks=follow)
        print(f"确认空目录数: {len(true_empties)}")
        _log_line(log_fp, f"true_empties={len(true_empties)}")

        # 输出 CSV：path,action,result
        with open(csv_path, "w", encoding="utf-8") as csv_fp:
            csv_fp.write("path,action,result\n")

            if mode == "preview":
                for item in true_empties:
                    line = f"{item.path},预览,将被处理\n"
                    csv_fp.write(line.replace("\n", "") + "\n")
                    print(f"{item.path} | 预览 | 将被处理")
                print("\n预览完成。若要执行，请重新运行并选择 delete 或 move。")
                return 0

            confirm = _human_choice(f"将对 {len(true_empties)} 个空文件夹执行 {mode}，确认继续？", ["y", "n"], "n")
            if confirm != "y":
                print("已取消。")
                return 0

            for item in true_empties:
                # 执行前再次确认“当前为空”
                if not _filter_true_empties([item], follow_symlinks=follow):
                    msg = "跳过（已不为空）"
                    csv_fp.write(f"{item.path},{mode},{msg}\n")
                    print(f"{item.path} | {mode} | {msg}")
                    continue

                if mode == "delete":
                    ok, msg = _delete_folder(item.path)
                elif mode == "move":
                    if archive_root is None:
                        ok, msg = False, "未设置归档目录"
                    else:
                        ok, msg = _move_folder(item.path, archive_root)
                else:
                    ok, msg = False, "未知模式"

                action = "删除" if mode == "delete" else "移动"
                result = "成功" if ok else "失败"
                csv_fp.write(f"{item.path},{action},{result} {msg}\n")
                _log_line(log_fp, f"{action} {result}: {item.path} | {msg}")
                print(f"{item.path} | {action} | {result} {msg}")

        print("\n完成。")
        print(f"- 日志: {log_path}")
        print(f"- 清单: {csv_path}")
        return 0


if __name__ == "__main__":
    raise SystemExit(main())

