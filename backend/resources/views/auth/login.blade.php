@extends('layouts.app')

@section('title', 'Log in - Tablet Control')

@section('content')
<div class="card" style="max-width:380px;margin:80px auto;padding:28px;">
    <h2 style="margin:0 0 20px;">Tablet Control</h2>
    <form method="POST" action="{{ url('/login') }}">
        @csrf
        <label style="display:block;margin-bottom:6px;">Email</label>
        <input type="email" name="email" value="{{ old('email') }}" required autofocus>
        <label style="display:block;margin:14px 0 6px;">Password</label>
        <input type="password" name="password" required>
        @error('email')
            <div style="color:var(--danger);margin-top:10px;">{{ $message }}</div>
        @enderror
        <label style="display:flex;gap:8px;align-items:center;margin:14px 0;">
            <input type="checkbox" name="remember" value="1"> Remember me
        </label>
        <button type="submit" class="btn-primary" style="width:100%;padding:10px;">Log in</button>
    </form>
</div>
@endsection
