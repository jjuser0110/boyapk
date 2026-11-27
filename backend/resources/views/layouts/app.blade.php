<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <meta name="csrf-token" content="{{ csrf_token() }}">
    <title>@yield('title', 'Tablet Control')</title>
    <style>
        :root {
            --bg: #f4f5f7; --card: #fff; --text: #1f2328; --muted: #6b7280; --line: #e5e7eb;
            --primary: #2563eb; --primary-dark: #1d4ed8; --danger: #dc2626; --ok: #16a34a; --warn: #d97706;
        }
        * { box-sizing: border-box; }
        body { margin: 0; font-family: system-ui, -apple-system, "Segoe UI", Roboto, sans-serif; background: var(--bg); color: var(--text); }
        header { background: #111827; color: #fff; padding: 14px 24px; display: flex; align-items: center; justify-content: space-between; }
        header h1 { font-size: 18px; margin: 0; }
        header form button { background: transparent; color: #d1d5db; border: 1px solid #4b5563; }
        main { max-width: 1100px; margin: 24px auto; padding: 0 16px; }
        .card { background: var(--card); border: 1px solid var(--line); border-radius: 10px; }
        button, .btn { font: inherit; font-size: 14px; padding: 7px 14px; border-radius: 6px; border: 1px solid transparent; cursor: pointer; }
        .btn-primary { background: var(--primary); color: #fff; }
        .btn-primary:hover { background: var(--primary-dark); }
        .btn-danger { background: var(--danger); color: #fff; }
        .btn-light { background: #fff; border-color: var(--line); color: var(--text); }
        button:disabled { opacity: .5; cursor: default; }
        input[type=text], input[type=email], input[type=password] { font: inherit; padding: 9px 11px; border: 1px solid var(--line); border-radius: 6px; width: 100%; }
    </style>
</head>
<body>
@auth
    <header>
        <h1>Tablet Control</h1>
        <form method="POST" action="{{ route('logout') }}">
            @csrf
            <button type="submit">Log out</button>
        </form>
    </header>
@endauth
<main>
    @yield('content')
</main>
@stack('scripts')
</body>
</html>
